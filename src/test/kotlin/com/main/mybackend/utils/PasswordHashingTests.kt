package com.main.mybackend.utils

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasswordHashingTests {

    @Test
    fun `hash is not the plain password and verifies`() = runBlocking {
        val hash = hashPassword("s3cret!")

        assertNotEquals("s3cret!", hash)
        assertTrue(hash.startsWith("{bcrypt}"))
        assertTrue(verifyPassword("s3cret!", hash))
        assertFalse(verifyPassword("wrong", hash))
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
