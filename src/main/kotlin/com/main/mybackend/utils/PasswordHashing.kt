package com.main.mybackend.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.security.crypto.factory.PasswordEncoderFactories
import org.springframework.security.crypto.password.PasswordEncoder
import java.security.SecureRandom
import java.util.Base64

private val secureRandom = SecureRandom()

/**
 * Delegating encoder: new hashes use bcrypt and are stored with an `{bcrypt}` prefix,
 * so the algorithm can be changed later while old hashes still verify.
 */
val passwordEncoder: PasswordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder()

/**
 * Hashes [plainPassword] for storage. Passwords are hashed (one-way), not encrypted:
 * the original value cannot be recovered, only checked with [verifyPassword].
 *
 * Bcrypt is deliberately slow, so this runs on [Dispatchers.Default] instead of
 * blocking a WebFlux event-loop thread.
 */
suspend fun hashPassword(plainPassword: String): String {
    require(plainPassword.isNotBlank()) { "Password must not be blank" }

    return withContext(Dispatchers.Default) {
        requireNotNull(passwordEncoder.encode(plainPassword))
    }
}

/**
 * Random URL-safe password from [byteCount] bytes of [SecureRandom]
 * (18 bytes = 24 characters, 144 bits of entropy).
 */
fun generateTemporaryPassword(byteCount: Int = 18): String {
    require(byteCount > 0) { "byteCount must be positive" }

    val bytes = ByteArray(byteCount).also(secureRandom::nextBytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

/** Returns true if [plainPassword] matches a hash produced by [hashPassword]. */
suspend fun verifyPassword(plainPassword: String, hashedPassword: String): Boolean =
    withContext(Dispatchers.Default) {
        passwordEncoder.matches(plainPassword, hashedPassword)
    }
