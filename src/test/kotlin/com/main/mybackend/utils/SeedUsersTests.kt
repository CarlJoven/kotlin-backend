package com.main.mybackend.utils

import com.main.mybackend.models.User
import com.main.mybackend.repositories.UsersRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * In-memory stand-in for [UsersRepository] that only implements what [seedUsers] calls.
 * Any other method throws, so an unexpected repository call fails the test loudly.
 */
private class FakeUsersRepository(initialCount: Int = 0) : UsersRepository by unsupported() {
    val saved = mutableListOf<User>()
    private val existing = initialCount

    override suspend fun count(): Long = (existing + saved.size).toLong()

    override fun <S : User> saveAll(entities: Iterable<S>): Flow<S> {
        saved += entities
        return entities.asFlow()
    }
}

private fun unsupported(): UsersRepository =
    Proxy.newProxyInstance(
        UsersRepository::class.java.classLoader,
        arrayOf(UsersRepository::class.java),
    ) { _, method, _ -> throw UnsupportedOperationException("${method.name} is not faked") } as UsersRepository

class SeedUsersTests {

    @Test
    fun `fakeUsers builds the requested number of users`() = runBlocking {
        assertEquals(10, fakeUsers(10).size)
        assertTrue(fakeUsers(0).isEmpty())
    }

    @Test
    fun `fakeUsers usernames are lowercase, sanitized and unique`() = runBlocking {
        val users = fakeUsers(100)

        users.forEach { user ->
            assertTrue(user.username.matches(Regex("[a-z0-9._]+")), "unexpected username: ${user.username}")
            assertTrue(user.email.startsWith("${user.username}@"), "email does not match username: ${user.email}")
        }
        assertEquals(users.size, users.map { it.username }.toSet().size)
        assertEquals(users.size, users.map { it.userId }.toSet().size)
    }

    @Test
    fun `seedUsers fills an empty table up to the target`() = runBlocking {
        val repository = FakeUsersRepository()

        val inserted = seedUsers(repository, targetCount = 5)

        assertEquals(5, inserted)
        assertEquals(5, repository.saved.size)
    }

    @Test
    fun `seedUsers inserts only the missing rows`() = runBlocking {
        val repository = FakeUsersRepository(initialCount = 3)

        assertEquals(2, seedUsers(repository, targetCount = 5))
        assertEquals(2, repository.saved.size)
    }

    @Test
    fun `seedUsers inserts nothing when the target is already reached`() = runBlocking {
        val repository = FakeUsersRepository(initialCount = 10)

        assertEquals(0, seedUsers(repository, targetCount = 5))
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `seedUsers is idempotent across repeated runs`() = runBlocking {
        val repository = FakeUsersRepository()

        seedUsers(repository, targetCount = 4)
        assertEquals(0, seedUsers(repository, targetCount = 4))
        assertEquals(4, repository.saved.size)
    }

    @Test
    fun `seedUsers rejects a negative target`() {
        assertThrows<IllegalArgumentException> {
            runBlocking { seedUsers(FakeUsersRepository(), targetCount = -1) }
        }
    }
}
