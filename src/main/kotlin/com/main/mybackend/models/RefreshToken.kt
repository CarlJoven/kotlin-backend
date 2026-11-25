package com.main.mybackend.models

import org.springframework.data.annotation.Id
import org.springframework.data.annotation.ReadOnlyProperty
import org.springframework.data.relational.core.mapping.Table
import java.time.OffsetDateTime
import java.util.UUID

@Table(schema = "auth", name = "refresh_tokens")
data class RefreshToken(
    @Id
    val id: Long? = null,
    // auth.users.id (internal key), not the public user_id UUID.
    val userId: Long,
    // Every token issued from one login shares a family, so reuse detection can revoke them all.
    val familyId: UUID,
    // SHA-256 hex of the cookie value; the raw value is never stored.
    val tokenHash: String,
    val expiresAt: OffsetDateTime,
    val revokedAt: OffsetDateTime? = null,
    val replacedBy: Long? = null,
    // Set by the column default; never written by the app.
    @ReadOnlyProperty
    val createdAt: OffsetDateTime? = null,
)
