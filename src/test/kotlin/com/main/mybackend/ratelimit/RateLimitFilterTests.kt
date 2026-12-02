package com.main.mybackend.ratelimit

import com.main.mybackend.configs.RateLimitProperties
import org.junit.jupiter.api.Test
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.server.WebFilterChain
import reactor.core.publisher.Mono
import java.net.InetSocketAddress
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RateLimitFilterTests {

    private val properties = RateLimitProperties(
        defaultLimit = RateLimitProperties.Rule(name = "default", capacity = 3, period = Duration.ofMinutes(1)),
        rules = listOf(
            RateLimitProperties.Rule(
                name = "login", methods = listOf("post"), paths = listOf("/api/v1/auth/login"),
                capacity = 1, period = Duration.ofMinutes(1),
            ),
            RateLimitProperties.Rule(
                name = "user-subtree", paths = listOf("/api/v1/user/**"),
                capacity = 2, period = Duration.ofMinutes(1),
            ),
        ),
    )

    private val filter = RateLimitFilter(properties)

    /** Runs one request through the filter; returns the exchange and whether the chain was reached. */
    private fun send(
        method: HttpMethod,
        path: String,
        ip: String = "10.0.0.1",
        filter: RateLimitFilter = this.filter,
    ): Pair<MockServerWebExchange, Boolean> {
        val request = MockServerHttpRequest.method(method, path)
            .remoteAddress(InetSocketAddress(ip, 12345))
            .build()
        val exchange = MockServerWebExchange.from(request)
        var reachedChain = false
        val chain = WebFilterChain { reachedChain = true; Mono.empty() }

        filter.filter(exchange, chain).block()
        return exchange to reachedChain
    }

    @Test
    fun `allowed requests pass through with rate limit headers`() {
        val (exchange, passed) = send(HttpMethod.GET, "/api/v1/users")

        assertTrue(passed)
        assertNull(exchange.response.statusCode)
        assertEquals("3", exchange.response.headers.getFirst("X-RateLimit-Limit"))
        assertEquals("2", exchange.response.headers.getFirst("X-RateLimit-Remaining"))
    }

    @Test
    fun `over the limit gets 429 with Retry-After and a JSON body, without reaching the handler`() {
        send(HttpMethod.POST, "/api/v1/auth/login")
        val (exchange, passed) = send(HttpMethod.POST, "/api/v1/auth/login")

        assertEquals(false, passed)
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, exchange.response.statusCode)
        assertEquals("60", exchange.response.headers.getFirst(HttpHeaders.RETRY_AFTER))
        assertEquals(MediaType.APPLICATION_JSON, exchange.response.headers.contentType)
        assertEquals("0", exchange.response.headers.getFirst("X-RateLimit-Remaining"))
        assertEquals(
            """{"error":"Too many requests, please try again later"}""",
            exchange.response.bodyAsString.block()
        )
    }

    @Test
    fun `rule methods are matched case-insensitively and other methods fall through to the next rule`() {
        // GET /api/v1/auth/login does not match the POST-only login rule (or user-subtree), so default applies.
        repeat(3) { assertTrue(send(HttpMethod.GET, "/api/v1/auth/login").second) }
        assertEquals(false, send(HttpMethod.GET, "/api/v1/auth/login").second)

        // The login rule still has its own, untouched bucket.
        assertTrue(send(HttpMethod.POST, "/api/v1/auth/login").second)
    }

    @Test
    fun `wildcard paths share one bucket per client`() {
        assertTrue(send(HttpMethod.POST, "/api/v1/user/resetPassword").second)
        assertTrue(send(HttpMethod.PATCH, "/api/v1/user/some-uuid").second)
        assertEquals(false, send(HttpMethod.GET, "/api/v1/user/getUserByUsername").second)
    }

    @Test
    fun `each client IP has its own bucket`() {
        send(HttpMethod.POST, "/api/v1/auth/login", ip = "10.0.0.1")

        assertEquals(false, send(HttpMethod.POST, "/api/v1/auth/login", ip = "10.0.0.1").second)
        assertTrue(send(HttpMethod.POST, "/api/v1/auth/login", ip = "10.0.0.2").second)
    }

    @Test
    fun `CORS preflights are never limited`() {
        repeat(10) { assertTrue(send(HttpMethod.OPTIONS, "/api/v1/auth/login").second) }
    }

    @Test
    fun `disabled filter lets everything through without headers`() {
        val disabled = RateLimitFilter(properties.copy(enabled = false))

        repeat(10) {
            val (exchange, passed) = send(HttpMethod.POST, "/api/v1/auth/login", filter = disabled)
            assertTrue(passed)
            assertNull(exchange.response.headers.getFirst("X-RateLimit-Limit"))
        }
    }

    @Test
    fun `rules reject non-positive capacity or period`() {
        val badCapacity = runCatching {
            RateLimitProperties.Rule(name = "bad", capacity = 0, period = Duration.ofMinutes(1))
        }
        val badPeriod = runCatching {
            RateLimitProperties.Rule(name = "bad", capacity = 1, period = Duration.ZERO)
        }

        assertTrue(badCapacity.exceptionOrNull() is IllegalArgumentException)
        assertTrue(badPeriod.exceptionOrNull() is IllegalArgumentException)
    }
}
