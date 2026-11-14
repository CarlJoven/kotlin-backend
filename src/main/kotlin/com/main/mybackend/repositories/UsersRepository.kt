package com.main.mybackend.repositories

import com.main.mybackend.models.User
import kotlinx.coroutines.flow.Flow
import org.springframework.data.repository.kotlin.CoroutineCrudRepository
import org.springframework.stereotype.Repository

@Repository
interface UsersRepository : CoroutineCrudRepository<User, Long> {
    suspend fun findByUserId(uuid: String): User?

    suspend fun findByUsernameIgnoreCaseAndDeletedAtIsNull(username: String): User?

    // Custom query returning a stream of matching users
    fun findByFirstNameContainingIgnoreCaseAndDeletedAtIsNull(firstName: String): Flow<User>

    suspend fun deleteByUserId(uuid: String)
}
