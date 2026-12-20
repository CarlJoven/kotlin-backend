package com.main.mybackend.utils

import com.main.mybackend.repositories.UsersRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** In-memory `id -> password` table; only the two queries the backfill uses are implemented. */
private class FakePasswordsRepository(val passwords: MutableMap<Long, String?>) : UsersRepository by unsupportedRepository() {
    override fun findIdsWithoutPassword(limit: Int): Flow<Long> =
        passwords.filterValues { it == null }.keys.sorted().take(limit).asFlow()

    override suspend fun setPasswordIfNull(id: Long, password: String): Long {
        if (passwords[id] != null) return 0
        passwords[id] = password
        return 1
    }
}

private fun unsupportedRepository(): UsersRepository =
    Proxy.newProxyInstance(
        UsersRepository::class.java.classLoader,
        arrayOf(UsersRepository::class.java),
    ) { _, method, _ -> throw UnsupportedOperationException("${method.name} is not faked") } as UsersRepository

class BackfillPasswordsTests {

    @Test
    fun `sets a verifiable hash on every user without a password, across batches`() = runBlocking {
        val repository = FakePasswordsRepository(mutableMapOf(1L to null, 2L to null, 3L to null))

        assertEquals(3, backfillMissingPasswords(repository, batchSize = 2))

        repository.passwords.values.forEach { hash ->
            assertTrue(hash!!.startsWith("{argon2}"), "not an Argon2id hash: $hash")
        }
        assertEquals(3, repository.passwords.values.toSet().size, "every user should get a different hash")
    }

    @Test
    fun `leaves existing passwords untouched`() = runBlocking {
        val repository = FakePasswordsRepository(mutableMapOf(1L to "{bcrypt}existing", 2L to null))

        assertEquals(1, backfillMissingPasswords(repository))
        assertEquals("{bcrypt}existing", repository.passwords[1L])
    }

    @Test
    fun `does nothing when every user has a password`() = runBlocking {
        val repository = FakePasswordsRepository(mutableMapOf(1L to "{bcrypt}existing"))

        assertEquals(0, backfillMissingPasswords(repository))
    }

    @Test
    fun `rejects a non-positive batch size`() {
        assertThrows<IllegalArgumentException> {
            runBlocking { backfillMissingPasswords(FakePasswordsRepository(mutableMapOf()), batchSize = 0) }
        }
    }

    @Test
    fun `temporary passwords are random and URL-safe`() {
        val password = generateTemporaryPassword()

        assertEquals(24, password.length)
        assertTrue(password.matches(Regex("[A-Za-z0-9_-]+")))
        assertNotEquals(password, generateTemporaryPassword())
    }
}
