package com.main.mybackend.models

import org.springframework.data.annotation.Id
import org.springframework.data.annotation.ReadOnlyProperty
import org.springframework.data.annotation.Version
import org.springframework.data.relational.core.mapping.Table
import org.springframework.data.relational.core.mapping.Column
import java.time.OffsetDateTime
import java.util.UUID

@Table(schema = "auth", name = "settings")
data class Setting(
    @Id
    val id: Long? = null,
    val settingId: UUID = UUID.randomUUID(),
    val allowLocationTracking: Boolean = false,
    // Set by the column default; never written by the app.
    @ReadOnlyProperty
    val createdAt: OffsetDateTime? = null,
    // Bumped by the update_users_modtime trigger; never written by the app.
    @ReadOnlyProperty
    val updatedAt: OffsetDateTime? = null,
    val deletedAt: OffsetDateTime? = null,
    val isDeleted: Boolean = false,
    @Column("user_id")
    val userId: UUID,
    // Optimistic locking: 0 marks a new entity; Spring writes 1 on insert and bumps it on every save.
    @Version
    val version: Int = 0
)
