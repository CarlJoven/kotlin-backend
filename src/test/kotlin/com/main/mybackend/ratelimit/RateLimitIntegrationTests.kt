package com.main.mybackend.ratelimit

import com.main.mybackend.configs.Profiles
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.reactive.server.WebTestClient

/**
 * The filter wired into the real app: runs for actual routes, and sits after the security chain so
 * a 429 still carries CORS headers. Needs a reachable Postgres, like contextLoads.
 */
@SpringBootTest(
    properties = [
        "app.auth.allowed-origins=http://localhost:5173",
        "app.rate-limit.rules[0].name=login",
        "app.rate-limit.rules[0].methods[0]=POST",
        "app.rate-limit.rules[0].paths[0]=/api/v1/auth/login",
        "app.rate-limit.rules[0].capacity=2",
        "app.rate-limit.rules[0].period=1m",
    ]
)
@ActiveProfiles(Profiles.DEV)
class RateLimitIntegrationTests {

    @Autowired
    private lateinit var context: ApplicationContext

    private lateinit var client: WebTestClient

    @BeforeEach
    fun setUp() {
        // Absolute base URL: CORS compares Origin with the request's host and rejects a host-less request.
        client = WebTestClient.bindToApplicationContext(context).configureClient()
            .baseUrl("http://localhost:8080")
            .build()
    }

    private fun login(): WebTestClient.ResponseSpec =
        client.post().uri("/api/v1/auth/login")
            .header(HttpHeaders.ORIGIN, "http://localhost:5173")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("username" to "nobody", "password" to "wrong"))
            .exchange()

    @Test
    fun `login is limited and the 429 keeps CORS headers`() {
        repeat(2) {
            login().expectStatus().isUnauthorized
                .expectHeader().valueEquals("X-RateLimit-Limit", "2")
        }

        login().expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
            .expectHeader().exists(HttpHeaders.RETRY_AFTER)
            .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173")
            .expectBody().jsonPath("$.error").isEqualTo("Too many requests, please try again later")
    }
}
