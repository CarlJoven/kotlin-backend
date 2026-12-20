package com.main.mybackend.utils

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordHashingTests {

    @Test
    fun `hash is not the plain password and verifies`() = runBlocking {
        val hash = hashPassword("s3cret!")

        assertNotEquals("s3cret!", hash)
        assertTrue(hash.startsWith("{argon2}\$argon2id\$v=19\$m=19456,t=2,p=1\$"), "not an Argon2id hash: $hash")
        assertTrue(verifyPassword("s3cret!", hash))
        assertFalse(verifyPassword("wrong", hash))
    }

    @Test
    fun `legacy bcrypt hashes still verify`() = runBlocking {
        val legacy = "{bcrypt}" + BCryptPasswordEncoder().encode("s3cret!")

        assertTrue(verifyPassword("s3cret!", legacy))
        assertFalse(verifyPassword("wrong", legacy))
    }

    @Test
    fun `same password produces different hashes`() = runBlocking {
        assertNotEquals(hashPassword("s3cret!"), hashPassword("s3cret!"))
    }

    @Test
    fun `blank password is rejected`() {
        assertThrows<IllegalArgumentException> { runBlocking { hashPassword("  ") } }
    }
}
