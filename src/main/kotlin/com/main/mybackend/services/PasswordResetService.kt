package com.main.mybackend.services

import com.main.mybackend.configs.AuthProperties
import com.main.mybackend.models.PasswordResetToken
import com.main.mybackend.repositories.PasswordResetTokensRepository
import com.main.mybackend.repositories.RefreshTokensRepository
import com.main.mybackend.repositories.UsersRepository
import com.main.mybackend.utils.hashPassword
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.util.UriComponentsBuilder
import java.time.OffsetDateTime

/**
 * Forgot-password flow for users who are not logged in:
 *
 * 1. [requestReset] emails a single-use link (via [PasswordResetNotifier]) if the email belongs
 *    to an active user. It never reveals whether the email exists.
 * 2. [resetPassword] consumes the token, sets the new password and revokes every refresh token,
 *    so all sessions (including an attacker's) are logged out. The user then logs in again.
 */
@Service
class PasswordResetService(
    private val usersRepository: UsersRepository,
    private val passwordResetTokensRepository: PasswordResetTokensRepository,
    private val refreshTokensRepository: RefreshTokensRepository,
    private val tokenService: TokenService,
    private val notifier: PasswordResetNotifier,
    private val authProperties: AuthProperties,
) {

    @Transactional
    suspend fun requestReset(email: String) {
        val user = usersRepository.findActiveByEmail(email.trim()) ?: return
        val userId = requireNotNull(user.id)

        // Per-account cap: the per-IP limit alone does not stop many IPs from flooding one inbox.
        // Silently skipped, so the response still does not reveal whether the email exists.
        val windowStart = OffsetDateTime.now().minus(authProperties.passwordResetRequestWindow)
        if (passwordResetTokensRepository.countIssuedSince(userId, windowStart) >= authProperties.passwordResetMaxRequests) {
            return
        }

        // Only the newest link works.
        passwordResetTokensRepository.invalidateAllForUser(userId)

        // Same generator and hash as refresh tokens: 256 random bits, stored as SHA-256 hex.
        val tokenValue = tokenService.newRefreshTokenValue()
        passwordResetTokensRepository.save(
            PasswordResetToken(
                userId = userId,
                tokenHash = tokenService.hash(tokenValue),
                expiresAt = OffsetDateTime.now().plus(authProperties.passwordResetTokenTtl),
            )
        )

        val resetLink = UriComponentsBuilder.fromUriString(authProperties.passwordResetUrl)
            .queryParam("token", tokenValue)
            .build()
            .toUriString()
        notifier.sendResetLink(user, resetLink)
    }

    /**
     * Throws [IllegalArgumentException] for an unknown, used or expired token, or a blank password.
     * Any exception rolls the transaction back, so a failed attempt does not burn the token.
     */
    @Transactional
    suspend fun resetPassword(tokenValue: String, newPassword: String) {
        val token = passwordResetTokensRepository.consumeActive(tokenService.hash(tokenValue))
            ?: throw IllegalArgumentException(INVALID_TOKEN)

        val user = usersRepository.findById(token.userId)
        if (user == null || user.deletedAt != null || user.isDeleted) {
            throw IllegalArgumentException(INVALID_TOKEN)
        }

        usersRepository.save(user.copy(password = hashPassword(newPassword)))

        passwordResetTokensRepository.invalidateAllForUser(token.userId)
        refreshTokensRepository.revokeAllForUser(token.userId)
    }

    private companion object {
        const val INVALID_TOKEN = "Invalid or expired reset token"
    }
}
