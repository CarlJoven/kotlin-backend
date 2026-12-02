package com.main.mybackend.configs

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * `app.rate-limit.*`: per-client-IP token buckets for every endpoint (see RateLimitFilter).
 *
 * Each request is matched against [rules] in order; the first match wins, otherwise [defaultLimit]
 * applies. Every rule has its own bucket per client, so e.g. login attempts do not use up the
 * general allowance. A bucket holds `capacity` requests and refills fully over `period`.
 *
 * - [maxTrackedClients]: memory cap on tracked (rule, IP) pairs. Above it, idle buckets are
 *   evicted; if that is not enough, unseen clients are let through untracked (fail open).
 */
@ConfigurationProperties("app.rate-limit")
data class RateLimitProperties(
    val enabled: Boolean = true,
    val defaultLimit: Rule = Rule(name = "default", capacity = 120, period = Duration.ofMinutes(1)),
    val rules: List<Rule> = emptyList(),
    val maxTrackedClients: Int = 100_000,
) {
    data class Rule(
        val name: String,
        // Spring path patterns, e.g. /api/v1/auth/login or /api/v1/user/**. Empty matches everything.
        val paths: List<String> = emptyList(),
        // HTTP method names, e.g. [POST]. Empty matches every method.
        val methods: List<String> = emptyList(),
        val capacity: Long,
        val period: Duration,
    ) {
        init {
            require(capacity > 0) { "app.rate-limit rule '$name': capacity must be positive" }
            require(!period.isNegative && !period.isZero) { "app.rate-limit rule '$name': period must be positive" }
        }
    }
}
