package com.main.mybackend.services

import com.main.mybackend.configs.AuthProperties
import com.main.mybackend.configs.JwtConfiguration
import com.main.mybackend.models.User
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.jwt.JwtValidationException
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TokenServiceTests {

    private val properties = AuthProperties(
        jwtSecret = Base64.getEncoder().encodeToString(ByteArray(48) { it.toByte() }),
        issuer = "test-issuer",
    )
    private val jwtConfiguration = JwtConfiguration(properties)
    private val decoder = jwtConfiguration.jwtDecoder()
    private val tokenService = TokenService(jwtConfiguration.jwtEncoder(), properties)

    private val user = User(
        id = 1,
        userId = UUID.randomUUID(),
        username = "jdoe",
        email = "jdoe@example.com",
        password = "{noop}x",
        firstName = "John",
        lastName = "Doe",
    )

    @Test
    fun `access token round-trips through the decoder`() {
        val jwt = decoder.decode(tokenService.issueAccessToken(user)).block()!!

        assertEquals(user.userId.toString(), jwt.subject)
        assertEquals("jdoe", jwt.getClaimAsString("username"))
        // Not jwt.issuer: that parses iss as a URL.
        assertEquals("test-issuer", jwt.getClaimAsString("iss"))
        assertEquals(properties.accessTokenTtl, Duration.between(jwt.issuedAt, jwt.expiresAt))
    }

    @Test
    fun `expired access token is rejected`() {
        // Past the decoder's 60s clock skew.
        val issuedAt = Instant.now().minus(properties.accessTokenTtl).minusSeconds(120)
        val token = tokenService.issueAccessToken(user, now = issuedAt)

        assertFailsWith<JwtValidationException> { decoder.decode(token).block() }
    }

    @Test
    fun `token signed with another key is rejected`() {
        val otherProperties = properties.copy(jwtSecret = Base64.getEncoder().encodeToString(ByteArray(48) { 7 }))
        val otherConfiguration = JwtConfiguration(otherProperties)
        val foreignToken = TokenService(otherConfiguration.jwtEncoder(), otherProperties).issueAccessToken(user)

        assertFailsWith<Exception> { decoder.decode(foreignToken).block() }
    }

    @Test
    fun `refresh token values are random and hashes are deterministic`() {
        val first = tokenService.newRefreshTokenValue()
        val second = tokenService.newRefreshTokenValue()

        assertNotEquals(first, second)
        assertEquals(43, first.length)
        assertEquals(tokenService.hash(first), tokenService.hash(first))
        assertEquals(64, tokenService.hash(first).length)
        assertNotEquals(tokenService.hash(first), tokenService.hash(second))
    }

    @Test
    fun `refresh cookie is HttpOnly, Secure, SameSite=Strict and scoped to the auth path`() {
        val cookie = tokenService.refreshCookie("value")

        assertTrue(cookie.isHttpOnly)
        assertTrue(cookie.isSecure)
        assertEquals("Strict", cookie.sameSite)
        assertEquals("/api/v1/auth", cookie.path)
        assertEquals(properties.refreshTokenTtl, cookie.maxAge)
        assertEquals(Duration.ZERO, tokenService.clearRefreshCookie().maxAge)
    }

    @Test
    fun `short secret is refused`() {
        val weak = JwtConfiguration(properties.copy(jwtSecret = Base64.getEncoder().encodeToString(ByteArray(16))))

        assertFailsWith<IllegalStateException> { weak.jwtDecoder() }
    }
}
