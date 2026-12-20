package com.main.mybackend.utils

import com.main.mybackend.repositories.UsersRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList

const val DEFAULT_PASSWORD_BACKFILL_BATCH_SIZE = 100

/**
 * Gives every user in `auth.users` with a NULL password the hash of a random temporary
 * password and returns how many rows were updated. The plain passwords are discarded,
 * so those users need a password reset before they can log in.
 *
 * Works in batches of [batchSize]; the hashes in a batch are computed in parallel
 * because Argon2id is slow (tens of ms each).
 */
suspend fun backfillMissingPasswords(
    usersRepository: UsersRepository,
    batchSize: Int = DEFAULT_PASSWORD_BACKFILL_BATCH_SIZE,
): Int {
    require(batchSize > 0) { "batchSize must be positive" }

    var updated = 0

    while (true) {
        val ids = usersRepository.findIdsWithoutPassword(batchSize).toList()
        if (ids.isEmpty()) break

        val updatedInBatch = coroutineScope {
            ids.map { id ->
                async { usersRepository.setPasswordIfNull(id, hashPassword(generateTemporaryPassword())) }
            }.awaitAll().sum().toInt()
        }

        // Nothing changed (e.g. another process is filling the same rows): stop instead of looping.
        if (updatedInBatch == 0) break
        updated += updatedInBatch
    }

    return updated
}
