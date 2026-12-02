package com.main.mybackend.repositories

import com.main.mybackend.models.RefreshToken
import org.springframework.data.r2dbc.repository.Modifying
import org.springframework.data.r2dbc.repository.Query
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface RefreshTokensRepository : CoroutineCrudRepository<RefreshToken, Long> {

    /**
     * Atomically marks an active token as used and returns it, or null if it is unknown, expired or
     * already revoked. A single UPDATE means two concurrent refreshes with the same token cannot both win:
     * the second one waits for the first row lock and then no longer matches `revoked_at IS NULL`.
     */
    @Query(
        """
        UPDATE auth.refresh_tokens
        SET revoked_at = NOW()
        WHERE token_hash = :hash AND revoked_at IS NULL AND expires_at > NOW()
        RETURNING *;
    """
    )
    suspend fun consumeActive(@Param("hash") hash: String): RefreshToken?

    suspend fun findByTokenHash(tokenHash: String): RefreshToken?

    @Modifying
    @Query(
        """
        UPDATE auth.refresh_tokens
        SET replaced_by = :replacedBy
        WHERE id = :id;
    """
    )
    suspend fun markReplaced(@Param("id") id: Long, @Param("replacedBy") replacedBy: Long): Long

    @Modifying
    @Query(
        """
        UPDATE auth.refresh_tokens
        SET revoked_at = NOW()
        WHERE family_id = :familyId AND revoked_at IS NULL;
    """
    )
    suspend fun revokeFamily(@Param("familyId") familyId: UUID): Long

    /** Revokes every active refresh token of a user (all families/devices), e.g. after a password change. */
    @Modifying
    @Query(
        """
        UPDATE auth.refresh_tokens
        SET revoked_at = NOW()
        WHERE user_id = :userId AND revoked_at IS NULL;
    """
    )
    suspend fun revokeAllForUser(@Param("userId") userId: Long): Long
}
