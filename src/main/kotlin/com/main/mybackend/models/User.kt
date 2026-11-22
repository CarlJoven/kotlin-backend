package com.main.mybackend.models

import org.springframework.data.annotation.Id
import org.springframework.data.annotation.ReadOnlyProperty
import org.springframework.data.annotation.Version
import org.springframework.data.relational.core.mapping.Table
import java.time.OffsetDateTime
import java.util.UUID

@Table(schema = "auth", name = "users")
data class User(
    @Id
    val id: Long? = null,
    val userId: UUID = UUID.randomUUID(),
    val username: String,
    val email: String,
    val password: String,
    val firstName: String,
    val middleName: String? = null,
    val lastName: String,
    // Set by the column default; never written by the app.
    @ReadOnlyProperty
    val createdAt: OffsetDateTime? = null,
    // Bumped by the update_users_modtime trigger; never written by the app.
    @ReadOnlyProperty
    val updatedAt: OffsetDateTime? = null,
    val deletedAt: OffsetDateTime? = null,
    val isDeleted: Boolean = false,
    // Optimistic locking: 0 marks a new entity; Spring writes 1 on insert and bumps it on every save.
    @Version
    val version: Int = 0
)
