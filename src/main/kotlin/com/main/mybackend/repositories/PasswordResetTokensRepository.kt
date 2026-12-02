package com.main.mybackend.repositories

import com.main.mybackend.models.PasswordResetToken
import org.springframework.data.r2dbc.repository.Modifying
import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime

@Repository
interface PasswordResetTokensRepository : CoroutineCrudRepository<PasswordResetToken, Long> {

    /**
     * Atomically marks an unused, unexpired token as used and returns it, or null otherwise.
     * A single UPDATE means two concurrent resets with the same token cannot both succeed.
     */
    @Query(
        """
        UPDATE auth.password_reset_tokens
        SET used_at = NOW()
        WHERE token_hash = :hash AND used_at IS NULL AND expires_at > NOW()
        RETURNING *;
    """
    )
    suspend fun consumeActive(@Param("hash") hash: String): PasswordResetToken?

    /** Invalidates every outstanding token of a user, so only the newest link (or none) works. */
    @Modifying
    @Query(
        """
        UPDATE auth.password_reset_tokens
        SET used_at = NOW()
        WHERE user_id = :userId AND used_at IS NULL;
    """
    )
    suspend fun invalidateAllForUser(@Param("userId") userId: Long): Long

    /** Tokens issued to a user since [since], used or not; caps reset emails per account. */
    @Query(
        """
        SELECT COUNT(*)
        FROM auth.password_reset_tokens
        WHERE user_id = :userId AND created_at > :since;
    """
    )
    suspend fun countIssuedSince(@Param("userId") userId: Long, @Param("since") since: OffsetDateTime): Long
}
