package com.main.mybackend.services

import com.main.mybackend.configs.AuthProperties
import com.main.mybackend.configs.JwtConfiguration
import com.main.mybackend.models.User
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.jwt.BadJwtException
import org.springframework.security.oauth2.jwt.JwtValidationException
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TokenServiceTests {

    private val keyPair = KeyPairGenerator.getInstance("ML-DSA-65").generateKeyPair()
    private val properties = keyProperties(keyPair).copy(issuer = "test-issuer")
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
        val otherProperties = keyProperties(KeyPairGenerator.getInstance("ML-DSA-65").generateKeyPair()).copy(issuer = "test-issuer")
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
    fun `token header names the ML-DSA algorithm`() {
        val header = tokenService.issueAccessToken(user).substringBefore('.')
        val json = String(Base64.getUrlDecoder().decode(header))

        assertTrue(""""alg":"ML-DSA-65"""" in json, json)
    }

    @Test
    fun `tampered payload is rejected`() {
        val (header, payload, signature) = tokenService.issueAccessToken(user).split('.')
        val claims = String(Base64.getUrlDecoder().decode(payload)).replace("jdoe", "root")
        val forged = "$header.${Base64.getUrlEncoder().withoutPadding().encodeToString(claims.toByteArray())}.$signature"

        assertFailsWith<BadJwtException> { decoder.decode(forged).block() }
    }

    @Test
    fun `algorithm downgrade to none or HS256 is rejected`() {
        val (_, payload, signature) = tokenService.issueAccessToken(user).split('.')
        for (alg in listOf("none", "HS256")) {
            val header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"$alg","typ":"JWT"}""".toByteArray())

            assertFailsWith<BadJwtException>(alg) { decoder.decode("$header.$payload.$signature").block() }
        }
    }

    @Test
    fun `mismatched key pair is refused at startup`() {
        val other = KeyPairGenerator.getInstance("ML-DSA-65").generateKeyPair()
        val mismatched = JwtConfiguration(properties.copy(jwtPublicKey = keyProperties(other).jwtPublicKey))

        assertFailsWith<IllegalStateException> { mismatched.jwtDecoder() }
    }

    @Test
    fun `non ML-DSA keys are refused`() {
        val ec = KeyPairGenerator.getInstance("EC").generateKeyPair()

        assertFailsWith<IllegalStateException> { JwtConfiguration(keyProperties(ec)).jwtDecoder() }
        assertFailsWith<IllegalStateException> {
            JwtConfiguration(properties.copy(jwtPrivateKey = "not base64!")).jwtDecoder()
        }
    }

    @Test
    fun `PEM-formatted keys are accepted`() {
        val pem = "-----BEGIN PUBLIC KEY-----\n" +
            Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(keyPair.public.encoded) +
            "\n-----END PUBLIC KEY-----\n"
        val pemDecoder = JwtConfiguration(properties.copy(jwtPublicKey = pem)).jwtDecoder()

        assertEquals(user.userId.toString(), pemDecoder.decode(tokenService.issueAccessToken(user)).block()!!.subject)
    }

    private fun keyProperties(keyPair: KeyPair) = AuthProperties(
        jwtPrivateKey = Base64.getEncoder().encodeToString(keyPair.private.encoded),
        jwtPublicKey = Base64.getEncoder().encodeToString(keyPair.public.encoded),
    )
}
