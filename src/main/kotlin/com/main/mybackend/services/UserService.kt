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
import org.springframework.dao.OptimisticLockingFailureException
import com.main.mybackend.utils.hashPassword
import com.main.mybackend.utils.verifyPassword
import org.springframework.transaction.annotation.Transactional

data class UserDto(
    val userId: UUID,
    val username: String,
    val email: String,
    val firstName: String,
    val middleName: String?,
    val lastName: String,
    val createdAt: OffsetDateTime? = null,
    val updatedAt: OffsetDateTime? = null,
    val isDeleted: Boolean = false,
    // Send this back in PartialUser.version when patching, so stale edits are rejected.
    val version: Int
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
    isDeleted = this.isDeleted,
    version = this.version
)

data class PartialUser(
    val username: String?,
    val email: String?,
    val firstName: String?,
    val middleName: String?,
    val lastName: String?,
    val isDeleted: Boolean?,
    // The version the client last read. When set, the patch is rejected if the user changed since.
    val version: Int
)

@Service
class UserService(
    private val userRepository: UsersRepository,
    private val authService: AuthService
) {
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
        val hashedPassword = hashPassword(user.password)

        // Always insert: a client-supplied id or version would make save() run an UPDATE instead.
        val newUser = userRepository.save(user.copy(id = null, password = hashedPassword, version = 0))

        return newUser
    }

    suspend fun updateUser(uuid: String, partialUser: PartialUser): User {
        try {
            val user = userRepository.findByUserId(uuid) ?: throw IllegalArgumentException("User not found")

            val expectedVersion = partialUser.version
            // 0 would make save() treat the copy as new and try an INSERT.
            if (expectedVersion < 1) throw IllegalArgumentException("Invalid version")
            // Fail fast on a stale read; save() still guards the race between this check and the UPDATE.
            if (expectedVersion != user.version) {
                throw OptimisticLockingFailureException(
                    "User $uuid is at version ${user.version}, request expected $expectedVersion"
                )
            }

            val copyOfTheUser = user.copy(
                version = expectedVersion,
                username = partialUser.username ?: user.username,
                email = partialUser.email ?: user.email,
                firstName = partialUser.firstName ?: user.firstName,
                middleName = partialUser.middleName ?: user.middleName,
                lastName = partialUser.lastName ?: user.lastName,
                isDeleted = partialUser.isDeleted ?: user.isDeleted
            )

            // Return the saved entity: it carries the version Spring just incremented.
            return userRepository.save(copyOfTheUser)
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

    /**
     * Changes the password of the user identified by [userId], which must come from the
     * caller's authenticated JWT subject (never from the request body), so users can only
     * change their own password.
     *
     * All of the user's refresh tokens are revoked in the same transaction, so every other
     * session is logged out (access tokens already issued still work until they expire), and a
     * new token pair is returned so the caller stays signed in.
     */
    @Transactional
    suspend fun setUserPassword(userId: UUID, newPassword: String, currentPassword: String): AuthTokens {
        val currUser = userRepository.findByUserId(userId.toString())
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)

        if (!verifyPassword(currentPassword, currUser.password)) {
            throw IllegalArgumentException("Current password is incorrect")
        }

        val hashedNewPassword = hashPassword(newPassword)
        val copyOfUser = currUser.copy(
            password = hashedNewPassword
        )

        val savedUser = userRepository.save(copyOfUser)

        return authService.revokeAllAndReissue(savedUser)
    }
}   
