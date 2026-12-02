package com.main.mybackend.ratelimit

import com.main.mybackend.configs.RateLimitProperties
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

class RateLimiterTests {

    private var now = 0L
    private val limiter = RateLimiter(maxTrackedClients = 100) { now }
    private val rule = RateLimitProperties.Rule(name = "test", capacity = 3, period = Duration.ofSeconds(30))

    @Test
    fun `allows up to capacity then rejects with retry-after`() {
        repeat(3) { assertTrue(limiter.tryConsume(rule, "1.2.3.4").allowed) }

        val rejected = limiter.tryConsume(rule, "1.2.3.4")
        assertFalse(rejected.allowed)
        assertEquals(0, rejected.remaining)
        // One token refills every 10s.
        assertEquals(10, rejected.retryAfterSeconds)
    }

    @Test
    fun `refills over time`() {
        repeat(3) { limiter.tryConsume(rule, "1.2.3.4") }

        now += Duration.ofSeconds(10).toNanos()
        assertTrue(limiter.tryConsume(rule, "1.2.3.4").allowed)
        assertFalse(limiter.tryConsume(rule, "1.2.3.4").allowed)
    }

    @Test
    fun `clients and rules have separate buckets`() {
        repeat(3) { limiter.tryConsume(rule, "1.2.3.4") }

        assertTrue(limiter.tryConsume(rule, "5.6.7.8").allowed)
        assertTrue(limiter.tryConsume(rule.copy(name = "other"), "1.2.3.4").allowed)
    }

    @Test
    fun `never refills above capacity`() {
        now += Duration.ofHours(1).toNanos()

        repeat(3) { assertTrue(limiter.tryConsume(rule, "1.2.3.4").allowed) }
        assertFalse(limiter.tryConsume(rule, "1.2.3.4").allowed)
    }

    @Test
    fun `idle buckets are evicted to make room for new clients`() {
        val small = RateLimiter(maxTrackedClients = 1) { now }
        small.tryConsume(rule, "1.2.3.4")

        // After a full period the first bucket is evicted, so the new client is tracked and limited.
        now += rule.period.toNanos()
        repeat(3) { assertTrue(small.tryConsume(rule, "5.6.7.8").allowed) }
        assertFalse(small.tryConsume(rule, "5.6.7.8").allowed)
    }

    @Test
    fun `fails open when too many clients are tracked`() {
        val small = RateLimiter(maxTrackedClients = 1) { now }
        small.tryConsume(rule, "1.2.3.4")

        repeat(5) { assertTrue(small.tryConsume(rule, "5.6.7.8").allowed) }
    }
}
