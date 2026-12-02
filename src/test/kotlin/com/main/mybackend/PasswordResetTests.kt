package com.main.mybackend

import com.main.mybackend.configs.Profiles
import com.main.mybackend.models.User
import com.main.mybackend.services.PasswordResetNotifier
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.web.util.UriComponentsBuilder
import java.util.Collections
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Records reset links instead of logging them, so tests can follow them. */
class CapturingPasswordResetNotifier : PasswordResetNotifier {
    val links: MutableList<Pair<String, String>> = Collections.synchronizedList(mutableListOf())

    override suspend fun sendResetLink(user: User, resetLink: String) {
        links += user.email to resetLink
    }

    fun linksFor(email: String): List<String> = synchronized(links) { links.filter { it.first == email }.map { it.second } }
}

/** End-to-end tests for the forgot-password flow (`requestPasswordReset` / `resetPassword`). */
@SpringBootTest
@ActiveProfiles(Profiles.DEV)
class PasswordResetTests : AuthTestSupport() {

    @TestConfiguration
    class NotifierConfig {
        @Bean
        @Primary
        fun capturingPasswordResetNotifier() = CapturingPasswordResetNotifier()
    }

    @Autowired
    private lateinit var notifier: CapturingPasswordResetNotifier

    @Autowired
    private lateinit var databaseClient: DatabaseClient

    private val newPassword = "a brand new passphrase"
    private val email get() = "$username@example.com"

    private fun requestReset(email: String): WebTestClient.ResponseSpec =
        client.post().uri("/api/v1/user/requestPasswordReset")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("email" to email))
            .exchange()

    private fun resetPassword(token: String, password: String = newPassword): WebTestClient.ResponseSpec =
        client.post().uri("/api/v1/user/resetPassword")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("token" to token, "newPassword" to password))
            .exchange()

    private fun tokenFrom(link: String): String =
        assertNotNull(UriComponentsBuilder.fromUriString(link).build().queryParams.getFirst("token"))

    private fun requestAndGetToken(): String {
        requestReset(email).expectStatus().isAccepted
        return tokenFrom(notifier.linksFor(email).last())
    }

    @Test
    fun `request answers the same for known and unknown emails`() {
        val known = requestReset(email).expectStatus().isAccepted
            .expectBody(String::class.java).returnResult().responseBody
        val unknown = requestReset("nobody_${UUID.randomUUID()}@example.com").expectStatus().isAccepted
            .expectBody(String::class.java).returnResult().responseBody

        assertEquals(known, unknown)
        assertEquals(1, notifier.linksFor(email).size)
    }

    @Test
    fun `email lookup is case-insensitive and the link points at the configured page`() {
        requestReset(email.uppercase()).expectStatus().isAccepted

        val link = notifier.linksFor(email).single()
        assertTrue(link.startsWith("http://localhost:5173/reset-password?token="), link)
    }

    @Test
    fun `blank or missing email is a 400`() {
        requestReset(" ").expectStatus().isBadRequest
        client.post().uri("/api/v1/user/requestPasswordReset")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(emptyMap<String, String>())
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `endpoints are public`() {
        // No Authorization header anywhere in this class; a 401 here would mean the routes are protected.
        requestReset(email).expectStatus().isAccepted
        resetPassword("unknown-token").expectStatus().isBadRequest
    }

    @Test
    fun `reset sets the new password and logs out every session`() {
        val session = login().toSession()
        val token = requestAndGetToken()

        resetPassword(token).expectStatus().isOk

        login().expectStatus().isUnauthorized
        login(pass = newPassword).expectStatus().isOk
        refresh(session.refreshCookie).expectStatus().isUnauthorized
    }

    @Test
    fun `token is single-use`() {
        val token = requestAndGetToken()

        resetPassword(token).expectStatus().isOk
        resetPassword(token, "yet another passphrase")
            .expectStatus().isBadRequest
            .expectBody().jsonPath("$.message").isEqualTo("Invalid or expired reset token")

        login(pass = newPassword).expectStatus().isOk
    }

    @Test
    fun `requesting a new link invalidates the previous one`() {
        val first = requestAndGetToken()
        val second = requestAndGetToken()

        resetPassword(first).expectStatus().isBadRequest
        resetPassword(second).expectStatus().isOk
    }

    @Test
    fun `expired token is rejected`() {
        val token = requestAndGetToken()
        databaseClient.sql(
            """
            UPDATE auth.password_reset_tokens
            SET expires_at = NOW() - INTERVAL '1 minute'
            WHERE user_id = (SELECT id FROM auth.users WHERE username = :username)
            """
        )
            .bind("username", username)
            .fetch().rowsUpdated().block()

        resetPassword(token).expectStatus().isBadRequest
        login().expectStatus().isOk
    }

    @Test
    fun `blank new password is rejected without using up the token`() {
        val token = requestAndGetToken()

        resetPassword(token, " ").expectStatus().isBadRequest
        resetPassword(token).expectStatus().isOk
    }

    @Test
    fun `at most three links per account per window`() {
        repeat(5) { requestReset(email).expectStatus().isAccepted }

        assertEquals(3, notifier.linksFor(email).size)
    }
}
