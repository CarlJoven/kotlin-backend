package com.main.mybackend.utils

import com.main.mybackend.models.User
import com.main.mybackend.repositories.UsersRepository
import kotlinx.coroutines.flow.count
import net.datafaker.Faker
import java.util.UUID
import com.main.mybackend.utils.generateTemporaryPassword
import com.main.mybackend.utils.hashPassword

const val DEFAULT_SEED_USER_COUNT = 50

/**
 * Builds [count] fake users. Username and email get a random suffix so they stay
 * unique against the UNIQUE constraints, even across repeated seed runs.
 */
suspend fun fakeUsers(count: Int, faker: Faker = Faker()): List<User> = List(count) {
    val firstName = faker.name().firstName()
    val lastName = faker.name().lastName()
    val suffix = UUID.randomUUID().toString().take(8)
    // Stored lowercase because UsersRepository.findByUsername matches on LOWER(username).
    val username = "${firstName}.${lastName}.$suffix".lowercase().replace(Regex("[^a-z0-9._]"), "")
    val password = hashPassword(generateTemporaryPassword())

    User(
        userId = UUID.randomUUID(),
        username = username,
        email = "$username@${faker.internet().domainName()}",
        firstName = firstName,
        middleName = if (faker.bool().bool()) faker.name().firstName() else null,
        lastName = lastName,
        password = password
    )
}

/**
 * Tops `auth.users` up to [targetCount] rows with fake data and returns how many were inserted.
 * Raising [targetCount] later inserts only the difference; if the table already has
 * that many rows, nothing is inserted.
 */
suspend fun seedUsers(
    usersRepository: UsersRepository,
    targetCount: Int = DEFAULT_SEED_USER_COUNT,
    faker: Faker = Faker(),
): Int {
    require(targetCount >= 0) { "targetCount must not be negative" }

    val missing = targetCount - usersRepository.count().toInt()
    if (missing <= 0) return 0

    return usersRepository.saveAll(fakeUsers(missing, faker)).count()
}
