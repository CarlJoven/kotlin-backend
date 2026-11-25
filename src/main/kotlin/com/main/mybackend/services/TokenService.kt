package com.main.mybackend.services

import com.main.mybackend.configs.AuthProperties
import com.main.mybackend.models.User
import org.springframework.http.ResponseCookie
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.stereotype.Service
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.HexFormat

/** Builds access tokens, raw refresh token values and the refresh cookie. Holds no state. */
@Service
class TokenService(
    private val jwtEncoder: JwtEncoder,
    private val authProperties: AuthProperties,
) {
    private val secureRandom = SecureRandom()

    /** Short-lived HS256 JWT. `sub` is the public user UUID, never the internal numeric id. */
    fun issueAccessToken(user: User, now: Instant = Instant.now()): String {
        val claims = JwtClaimsSet.builder()
            .issuer(authProperties.issuer)
            .subject(user.userId.toString())
            .issuedAt(now)
            .expiresAt(now.plus(authProperties.accessTokenTtl))
            .claim("username", user.username)
            .build()
        val header = JwsHeader.with(MacAlgorithm.HS256).build()

        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue
    }

    /** 256 bits from [SecureRandom], base64url without padding (43 characters). */
    fun newRefreshTokenValue(): String {
        val bytes = ByteArray(32).also(secureRandom::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /**
     * SHA-256 hex of a refresh token value. A fast unsalted hash is enough here (unlike passwords)
     * because the value is 256 random bits, so it cannot be brute-forced from a leaked hash.
     */
    fun hash(refreshTokenValue: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(refreshTokenValue.toByteArray(Charsets.UTF_8))
        return HexFormat.of().formatHex(digest)
    }

    fun refreshCookie(refreshTokenValue: String): ResponseCookie =
        cookie(refreshTokenValue, authProperties.refreshTokenTtl)

    /** Same name/path/attributes as [refreshCookie] with Max-Age=0, so the browser deletes it. */
    fun clearRefreshCookie(): ResponseCookie = cookie("", Duration.ZERO)

    // HttpOnly: unreadable from JS. SameSite=Strict: never sent on cross-site requests (CSRF protection
    // for /refresh and /logout). Path: only sent to the auth endpoints, not with every API call.
    private fun cookie(value: String, maxAge: Duration): ResponseCookie =
        ResponseCookie.from(authProperties.cookieName, value)
            .httpOnly(true)
            .secure(authProperties.cookieSecure)
            .sameSite("Strict")
            .path(authProperties.cookiePath)
            .maxAge(maxAge)
            .build()
}
