package com.main.mybackend.configs

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/**
 * `app.auth.*` settings for the JWT access token / cookie refresh token flow.
 *
 * - [jwtSecret]: base64-encoded HMAC key, at least 32 bytes once decoded (`openssl rand -base64 48`).
 * - [cookieSecure]: keep `true` outside local http development; browsers drop Secure cookies on plain http.
 * - [allowedOrigins]: CORS origins allowed to call the API with credentials. Leave empty when the SPA
 *   is served from the same origin or through a dev proxy.
 * - [passwordResetUrl]: SPA page that receives the reset token as `?token=...` and posts it to
 *   `POST /api/v1/user/resetPassword`.
 * - [passwordResetTokenTtl]: how long an emailed reset link stays valid.
 * - [passwordResetMaxRequests] / [passwordResetRequestWindow]: at most this many reset links per
 *   account per window, whatever IPs ask for them (extra requests are silently ignored).
 * - [reuseGracePeriod]: a rotated refresh token presented again within this window is treated as a
 *   benign race (e.g. two tabs refreshing at once) instead of token theft.
 */
@ConfigurationProperties("app.auth")
data class AuthProperties(
    val jwtSecret: String,
    val issuer: String = "mybackend",
    val accessTokenTtl: Duration = Duration.ofMinutes(15),
    val refreshTokenTtl: Duration = Duration.ofDays(14),
    val cookieName: String = "refresh_token",
    val cookieSecure: Boolean = true,
    val cookiePath: String = "/api/v1/auth",
    val allowedOrigins: List<String> = emptyList(),
    val reuseGracePeriod: Duration = Duration.ofSeconds(10),
    val passwordResetUrl: String = "http://localhost:5173/reset-password",
    val passwordResetTokenTtl: Duration = Duration.ofMinutes(30),
    val passwordResetMaxRequests: Long = 3,
    val passwordResetRequestWindow: Duration = Duration.ofHours(1),
)
