package com.main.mybackend.services

import com.main.mybackend.models.User
import com.main.mybackend.repositories.UsersRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import org.springframework.http.HttpStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.OffsetDateTime
import java.util.UUID
import org.springframework.dao.DuplicateKeyException

data class UserDto(
    val userId: UUID,
    val username: String,
    val email: String,
    val firstName: String,
    val middleName: String?,
    val lastName: String,
    val createdAt: OffsetDateTime? = null,
    val updatedAt: OffsetDateTime? = null,
    val isDeleted: Boolean = false
)

fun User.toDto(): UserDto = UserDto(
    userId = this.userId,
    username = this.username,
    email = this.email,
    firstName = this.firstName,
    middleName = this.middleName,
    lastName = this.lastName,
    createdAt = this.createdAt,
    updatedAt = this.updatedAt,
    isDeleted = this.isDeleted
)

data class PartialUser(
    val username: String?,
    val email: String?,
    val firstName: String?,
    val middleName: String?,
    val lastName: String?,
    val isDeleted: Boolean?
)

@Service
class UserService(private val userRepository: UsersRepository) {
    suspend fun getUserByUsername(username: String): UserDto {
        val lowercaseUsername = username.lowercase()

        val user =
            userRepository.findByUsername(lowercaseUsername)
                ?: throw ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "User not found"
                )

        return user.toDto()
    }

    suspend fun getUsersByFirstName(firstName: String, limit: Int, page: Int): Flow<UserDto> {
        val lowercaseFirstName = firstName.lowercase()
        val offset = limit * page

        val users = userRepository.findByFirstName(lowercaseFirstName, limit, offset)

        return users.map { it.toDto() }
    }

    suspend fun getAllUsers(limit: Int, page: Int): Flow<UserDto> {
        val offset = limit * page

        val users = userRepository.findAllUsers(limit, offset)

        return users.map { it.toDto() }
    }

    suspend fun save(user: User): User {
        val newUser = userRepository.save(user)

        return newUser
    }

    suspend fun updateUser(uuid: String, partialUser: PartialUser): User {
        try {
            val user = userRepository.findByUserId(uuid) ?: throw IllegalArgumentException("User not found")

            val copyOfTheUser = user.copy(
                username = partialUser.username ?: user.username,
                email = partialUser.email ?: user.email,
                firstName = partialUser.firstName ?: user.firstName,
                middleName = partialUser.middleName ?: user.middleName,
                lastName = partialUser.lastName ?: user.lastName,
                isDeleted = partialUser.isDeleted ?: user.isDeleted
            )

            userRepository.save(copyOfTheUser)

            return copyOfTheUser
        } catch (exception: Exception) {
            if (exception is CancellationException) {
                currentCoroutineContext().ensureActive()
            }

            throw exception
        }
    }

    suspend fun deleteUser(uuid: String): Unit {
        userRepository.deleteByUserId(uuid)
    }
}   
