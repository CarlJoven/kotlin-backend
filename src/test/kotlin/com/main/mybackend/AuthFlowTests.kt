package com.main.mybackend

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
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Shared helpers for the end-to-end auth tests. Needs a reachable Postgres, like contextLoads.
 *
 * Rate limiting is off here: every test request comes from the same (absent) remote address, so a
 * few signups would trip the real limits. RateLimitFilterTests / RateLimitIntegrationTests cover it.
 */
@TestPropertySource(properties = ["app.rate-limit.enabled=false"])
abstract class AuthTestSupport {

    @Autowired
    private lateinit var context: ApplicationContext

    protected lateinit var client: WebTestClient

    protected val password = "correct horse battery staple"
    protected lateinit var username: String

    @BeforeEach
    fun setUp() {
        client = WebTestClient.bindToApplicationContext(context).configureClient().build()

        username = "auth_test_${UUID.randomUUID().toString().take(8)}"
        client.post().uri("/api/v1/user")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(
                mapOf(
                    "username" to username,
                    "email" to "$username@example.com",
                    "password" to password,
                    "firstName" to "Auth",
                    "lastName" to "Test",
                )
            )
            .exchange()
            .expectStatus().isOk
    }

    protected data class Session(val accessToken: String, val refreshCookie: String)

    protected fun login(user: String = username, pass: String = password): WebTestClient.ResponseSpec =
        client.post().uri("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("username" to user, "password" to pass))
            .exchange()

    protected fun refresh(refreshCookie: String?): WebTestClient.ResponseSpec =
        client.post().uri("/api/v1/auth/refresh")
            .apply { if (refreshCookie != null) cookie("refresh_token", refreshCookie) }
            .exchange()

    protected fun WebTestClient.ResponseSpec.toSession(): Session {
        val result = expectStatus().isOk
            .expectBody(Map::class.java)
            .returnResult()
        val accessToken = result.responseBody!!["accessToken"] as String
        val cookie = result.responseCookies.getFirst("refresh_token")
        assertNotNull(cookie)
        return Session(accessToken, cookie.value)
    }

    protected fun bearer(accessToken: String) = "Bearer $accessToken"

    protected fun getUsers(accessToken: String?): WebTestClient.ResponseSpec =
        client.get().uri("/api/v1/users")
            .apply { if (accessToken != null) header(HttpHeaders.AUTHORIZATION, "Bearer $accessToken") }
            .exchange()
}

@SpringBootTest
@ActiveProfiles(Profiles.DEV)
class AuthFlowTests : AuthTestSupport() {

    @Test
    fun `protected route needs a bearer token`() {
        getUsers(null)
            .expectStatus().isUnauthorized
            .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
        getUsers("not-a-jwt")
            .expectStatus().isUnauthorized
            .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, """Bearer error="invalid_token"""")
    }

    @Test
    fun `login sets a hardened refresh cookie and the access token works`() {
        val result = login().expectStatus().isOk
            .expectBody()
            .jsonPath("$.tokenType").isEqualTo("Bearer")
            .jsonPath("$.expiresIn").isEqualTo(900)
            .returnResult()
        val setCookie = result.responseHeaders.getFirst(HttpHeaders.SET_COOKIE)!!
        assertTrue("HttpOnly" in setCookie, setCookie)
        assertTrue("SameSite=Strict" in setCookie, setCookie)
        assertTrue("Path=/api/v1/auth" in setCookie, setCookie)

        val session = login().toSession()
        getUsers(session.accessToken).expectStatus().isOk
    }

    @Test
    fun `wrong password and unknown user get the same 401`() {
        val wrongPassword = login(pass = "nope").expectStatus().isUnauthorized
            .expectBody(String::class.java).returnResult().responseBody
        val unknownUser = login(user = "no_such_user_${UUID.randomUUID()}").expectStatus().isUnauthorized
            .expectBody(String::class.java).returnResult().responseBody

        assertEquals(wrongPassword, unknownUser)
    }

    @Test
    fun `refresh without a cookie is 401 (app startup while logged out)`() {
        refresh(null).expectStatus().isUnauthorized
    }

    @Test
    fun `refresh rotates the cookie and a race within the grace period does not revoke the family`() {
        val first = login().toSession()
        val second = refresh(first.refreshCookie).toSession()
        assertNotEquals(first.refreshCookie, second.refreshCookie)
        getUsers(second.accessToken).expectStatus().isOk

        // Old cookie again right away (e.g. another tab): rejected, but the new one keeps working.
        refresh(first.refreshCookie).expectStatus().isUnauthorized
        refresh(second.refreshCookie).toSession()
    }

    @Test
    fun `logout revokes the refresh token and clears the cookie`() {
        val session = login().toSession()

        val cleared = client.post().uri("/api/v1/auth/logout")
            .cookie("refresh_token", session.refreshCookie)
            .exchange()
            .expectStatus().isNoContent
            .returnResult(Void::class.java)
            .responseCookies.getFirst("refresh_token")
        assertEquals(0, cleared?.maxAge?.seconds)

        refresh(session.refreshCookie).expectStatus().isUnauthorized
    }
}

@SpringBootTest(properties = ["app.auth.reuse-grace-period=0s"])
@ActiveProfiles(Profiles.DEV)
class AuthReuseDetectionTests : AuthTestSupport() {

    @Test
    fun `reusing a rotated refresh token revokes the whole family`() {
        val first = login().toSession()
        val second = refresh(first.refreshCookie).toSession()

        refresh(first.refreshCookie).expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED)

        // The legitimate holder of the newest token is logged out too.
        refresh(second.refreshCookie).expectStatus().isUnauthorized
    }
}
