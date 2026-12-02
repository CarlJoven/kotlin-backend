package com.main.mybackend.models

import org.springframework.data.annotation.Id
import org.springframework.data.annotation.ReadOnlyProperty
import org.springframework.data.relational.core.mapping.Table
import java.time.OffsetDateTime

@Table(schema = "auth", name = "password_reset_tokens")
data class PasswordResetToken(
    @Id
    val id: Long? = null,
    // auth.users.id (internal key), not the public user_id UUID.
    val userId: Long,
    // SHA-256 hex of the emailed token; the raw value is never stored.
    val tokenHash: String,
    val expiresAt: OffsetDateTime,
    val usedAt: OffsetDateTime? = null,
    // Set by the column default; never written by the app.
    @ReadOnlyProperty
    val createdAt: OffsetDateTime? = null,
)
