package com.main.mybackend.ratelimit

import com.main.mybackend.configs.RateLimitProperties
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil
import kotlin.math.min

/** Outcome of one request against a bucket. [retryAfterSeconds] is 0 when [allowed]. */
data class RateLimitDecision(val allowed: Boolean, val limit: Long, val remaining: Long, val retryAfterSeconds: Long)

/**
 * In-memory token buckets keyed by (rule, client). State lives in this JVM only, so with several
 * app instances each one enforces the limits separately; move to a shared store (e.g. Redis) then.
 *
 * [nanoTime] is injectable for tests.
 */
class RateLimiter(
    private val maxTrackedClients: Int,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private class Bucket(var tokens: Double, var lastRefillNanos: Long, val fullRefillNanos: Long)

    private val buckets = ConcurrentHashMap<String, Bucket>()
    private val lastSweepNanos = AtomicLong(nanoTime())

    fun tryConsume(rule: RateLimitProperties.Rule, clientKey: String): RateLimitDecision {
        val now = nanoTime()
        sweepIfDue(now)

        val key = "${rule.name}|$clientKey"
        if (buckets.size >= maxTrackedClients && !buckets.containsKey(key)) {
            sweep(now)
            if (buckets.size >= maxTrackedClients) {
                log.warn("Rate limiter is tracking {} clients (max {}); letting {} through", buckets.size, maxTrackedClients, key)
                return RateLimitDecision(allowed = true, limit = rule.capacity, remaining = rule.capacity, retryAfterSeconds = 0)
            }
        }

        val capacity = rule.capacity.toDouble()
        val periodNanos = rule.period.toNanos()
        val tokensPerNano = capacity / periodNanos
        lateinit var decision: RateLimitDecision

        // compute() is atomic per key, so concurrent requests from one client cannot overspend.
        buckets.compute(key) { _, existing ->
            val bucket = existing ?: Bucket(capacity, now, periodNanos)
            bucket.tokens = min(capacity, bucket.tokens + (now - bucket.lastRefillNanos) * tokensPerNano)
            bucket.lastRefillNanos = now

            decision = if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0
                RateLimitDecision(true, rule.capacity, bucket.tokens.toLong(), 0)
            } else {
                val waitNanos = (1.0 - bucket.tokens) / tokensPerNano
                val retryAfter = ceil(waitNanos / NANOS_PER_SECOND).toLong().coerceAtLeast(1)
                RateLimitDecision(false, rule.capacity, 0, retryAfter)
            }
            bucket
        }
        return decision
    }

    private fun sweepIfDue(now: Long) {
        val last = lastSweepNanos.get()
        if (now - last >= SWEEP_INTERVAL_NANOS && lastSweepNanos.compareAndSet(last, now)) sweep(now)
    }

    // A bucket untouched for a full refill period is full again, which is the same as having no bucket.
    private fun sweep(now: Long) {
        buckets.entries.removeIf { (_, bucket) -> now - bucket.lastRefillNanos >= bucket.fullRefillNanos }
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000.0
        val SWEEP_INTERVAL_NANOS: Long = Duration.ofMinutes(1).toNanos()
    }
}
