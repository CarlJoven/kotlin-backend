package com.main.mybackend.services

import com.main.mybackend.configs.AuthProperties
import com.main.mybackend.models.RefreshToken
import com.main.mybackend.models.User
import com.main.mybackend.repositories.RefreshTokensRepository
import com.main.mybackend.repositories.UsersRepository
import com.main.mybackend.utils.generateTemporaryPassword
import com.main.mybackend.utils.passwordEncoder
import com.main.mybackend.utils.verifyPassword
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

/** Result of a successful login or refresh. [refreshToken] is the raw cookie value. */
data class AuthTokens(
    val accessToken: String,
    val expiresInSeconds: Long,
    val refreshToken: String,
)

/**
 * Login, refresh-token rotation and logout.
 *
 * Failures return null instead of throwing: [refresh] may revoke a token family on the way out,
 * and an exception would roll that revocation back.
 */
@Service
class AuthService(
    private val usersRepository: UsersRepository,
    private val refreshTokensRepository: RefreshTokensRepository,
    private val tokenService: TokenService,
    private val authProperties: AuthProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    // Verified against when the username does not exist, so unknown users take as long as wrong passwords.
    // Computed once at startup (Argon2id is slow), not on the event loop.
    private val dummyPasswordHash: String = requireNotNull(passwordEncoder.encode(generateTemporaryPassword()))

    @Transactional
    suspend fun login(username: String, password: String): AuthTokens? {
        // findByUsername compares against LOWER(username) and skips soft-deleted users.
        val user = usersRepository.findByUsername(username.lowercase())

        if (user == null) {
            verifyPassword(password, dummyPasswordHash)
            return null
        }
        if (!verifyPassword(password, user.password)) return null

        return issue(user, familyId = UUID.randomUUID()).second
    }

    @Transactional
    suspend fun refresh(refreshTokenValue: String?): AuthTokens? {
        if (refreshTokenValue.isNullOrBlank()) return null
        val hash = tokenService.hash(refreshTokenValue)

        val current = refreshTokensRepository.consumeActive(hash)
        if (current == null) {
            handleInactiveToken(hash)
            return null
        }

        val user = usersRepository.findById(current.userId)
        if (user == null || user.deletedAt != null || user.isDeleted) {
            refreshTokensRepository.revokeFamily(current.familyId)
            return null
        }

        val (newRow, tokens) = issue(user, current.familyId)
        refreshTokensRepository.markReplaced(requireNotNull(current.id), requireNotNull(newRow.id))
        return tokens
    }

    /** Revokes every token issued from the same login as [refreshTokenValue]. Unknown values are ignored. */
    @Transactional
    suspend fun logout(refreshTokenValue: String?) {
        if (refreshTokenValue.isNullOrBlank()) return

        refreshTokensRepository.findByTokenHash(tokenService.hash(refreshTokenValue))
            ?.let { refreshTokensRepository.revokeFamily(it.familyId) }
    }

    /**
     * Revokes every refresh token of [user] (all devices) and starts a fresh login family, so only
     * the caller stays signed in. Used after a password change; joins the caller's transaction.
     */
    @Transactional
    suspend fun revokeAllAndReissue(user: User): AuthTokens {
        refreshTokensRepository.revokeAllForUser(requireNotNull(user.id))

        return issue(user, familyId = UUID.randomUUID()).second
    }

    // A known but inactive token: expired, revoked by logout, or already rotated. Presenting a rotated
    // token again means two parties hold the same token (e.g. a stolen cookie), so the whole family is
    // revoked, unless it was rotated moments ago, which is usually two tabs refreshing at the same time.
    private suspend fun handleInactiveToken(hash: String) {
        val token = refreshTokensRepository.findByTokenHash(hash) ?: return
        val rotatedAt = token.revokedAt
        if (token.replacedBy == null || rotatedAt == null) return

        val graceEnd = rotatedAt.plus(authProperties.reuseGracePeriod)
        if (OffsetDateTime.now().isAfter(graceEnd)) {
            val revoked = refreshTokensRepository.revokeFamily(token.familyId)
            log.warn(
                "Refresh token reuse detected for user {}; revoked {} token(s) in family {}",
                token.userId, revoked, token.familyId
            )
        }
    }

    private suspend fun issue(user: User, familyId: UUID): Pair<RefreshToken, AuthTokens> {
        val refreshTokenValue = tokenService.newRefreshTokenValue()
        val saved = refreshTokensRepository.save(
            RefreshToken(
                userId = requireNotNull(user.id),
                familyId = familyId,
                tokenHash = tokenService.hash(refreshTokenValue),
                expiresAt = OffsetDateTime.now().plus(authProperties.refreshTokenTtl),
            )
        )

        val tokens = AuthTokens(
            accessToken = tokenService.issueAccessToken(user),
            expiresInSeconds = authProperties.accessTokenTtl.toSeconds(),
            refreshToken = refreshTokenValue,
        )
        return saved to tokens
    }
}
