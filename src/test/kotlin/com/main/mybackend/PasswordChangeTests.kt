package com.main.mybackend

import com.main.mybackend.configs.Profiles
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.reactive.server.WebTestClient
import java.util.UUID
import kotlin.test.assertNotEquals

/** End-to-end tests for `POST /api/v1/user/updateUserPassword` (logged-in password change). */
@SpringBootTest
@ActiveProfiles(Profiles.DEV)
class PasswordChangeTests : AuthTestSupport() {

    private val newPassword = "a brand new passphrase"

    private fun changePassword(accessToken: String?, body: Map<String, Any>): WebTestClient.ResponseSpec =
        client.post().uri("/api/v1/user/updateUserPassword")
            .contentType(MediaType.APPLICATION_JSON)
            .apply { if (accessToken != null) header(HttpHeaders.AUTHORIZATION, bearer(accessToken)) }
            .bodyValue(body)
            .exchange()

    @Test
    fun `requires a bearer token`() {
        changePassword(null, mapOf("currentPassword" to password, "newPassword" to newPassword))
            .expectStatus().isUnauthorized

        login().expectStatus().isOk
    }

    @Test
    fun `wrong current password is rejected and the password is unchanged`() {
        val session = login().toSession()

        changePassword(session.accessToken, mapOf("currentPassword" to "wrong", "newPassword" to newPassword))
            .expectStatus().isBadRequest
            .expectBody().jsonPath("$.message").isEqualTo("Current password is incorrect")

        login().expectStatus().isOk
        login(pass = newPassword).expectStatus().isUnauthorized
    }

    @Test
    fun `missing field is a 400 naming the field`() {
        val session = login().toSession()

        changePassword(session.accessToken, mapOf("currentPassword" to password))
            .expectStatus().isBadRequest
            .expectBody().jsonPath("$.message").isEqualTo("Missing or invalid field: newPassword")
    }

    @Test
    fun `success swaps the password, issues a new session and logs out other sessions`() {
        val otherDevice = login().toSession()
        val thisDevice = login().toSession()

        val reissued = changePassword(
            thisDevice.accessToken,
            mapOf("currentPassword" to password, "newPassword" to newPassword)
        ).toSession()
        assertNotEquals(thisDevice.refreshCookie, reissued.refreshCookie)

        // New credentials work, old ones do not.
        login(pass = newPassword).expectStatus().isOk
        login().expectStatus().isUnauthorized

        // Every refresh token from before the change is revoked; the reissued one works.
        refresh(otherDevice.refreshCookie).expectStatus().isUnauthorized
        refresh(thisDevice.refreshCookie).expectStatus().isUnauthorized
        refresh(reissued.refreshCookie).toSession()
        getUsers(reissued.accessToken).expectStatus().isOk
    }

    @Test
    fun `a user id in the body is ignored, so only the caller's password changes`() {
        val victim = username
        val attacker = "auth_test_${UUID.randomUUID().toString().take(8)}"
        client.post().uri("/api/v1/user")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(
                mapOf(
                    "username" to attacker,
                    "email" to "$attacker@example.com",
                    "password" to password,
                    "firstName" to "Auth",
                    "lastName" to "Test",
                )
            )
            .exchange()
            .expectStatus().isOk
        val attackerSession = login(user = attacker).toSession()

        // Old API shape with a numeric id; the server must use the JWT subject instead.
        changePassword(
            attackerSession.accessToken,
            mapOf("id" to 1, "currentPassword" to password, "newPassword" to newPassword)
        ).expectStatus().isOk

        login(user = victim).expectStatus().isOk
        login(user = victim, pass = newPassword).expectStatus().isUnauthorized
        login(user = attacker, pass = newPassword).expectStatus().isOk
    }
}
