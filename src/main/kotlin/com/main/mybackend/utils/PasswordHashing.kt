package com.main.mybackend.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.DelegatingPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import java.security.SecureRandom
import java.util.Base64

private val secureRandom = SecureRandom()

const val ARGON2_ENCODING_ID = "argon2"

/**
 * Argon2id (Spring's [Argon2PasswordEncoder] always uses the `id` variant) with the
 * OWASP-recommended minimum: 19 MiB memory, 2 iterations, parallelism 1,
 * a 16-byte salt and a 32-byte hash.
 */
private val argon2idEncoder = Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2)

/**
 * Delegating encoder: new hashes use Argon2id and are stored with an `{argon2}` prefix.
 * Older `{bcrypt}` hashes still verify.
 */
val passwordEncoder: PasswordEncoder = DelegatingPasswordEncoder(
    ARGON2_ENCODING_ID,
    mapOf(
        ARGON2_ENCODING_ID to argon2idEncoder,
        "bcrypt" to BCryptPasswordEncoder(),
    ),
)

/**
 * Hashes [plainPassword] for storage. Passwords are hashed (one-way), not encrypted:
 * the original value cannot be recovered, only checked with [verifyPassword].
 *
 * Argon2id is deliberately slow and memory-hard, so this runs on [Dispatchers.Default]
 * instead of blocking a WebFlux event-loop thread.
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
