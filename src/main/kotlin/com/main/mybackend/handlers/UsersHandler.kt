package com.main.mybackend.handlers

import com.main.mybackend.models.User
import com.main.mybackend.services.UserService
import com.main.mybackend.services.UserDto
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.server.ServerRequest
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.bodyAndAwait
import org.springframework.web.reactive.function.server.bodyValueAndAwait
import org.springframework.web.reactive.function.server.queryParamOrNull
import org.springframework.web.reactive.function.server.awaitBody
import org.springframework.web.server.ResponseStatusException
import org.springframework.http.HttpStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.springframework.web.reactive.function.server.pathVariableOrNull
import com.main.mybackend.services.PartialUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.springframework.web.reactive.function.server.buildAndAwait
import org.springframework.dao.DuplicateKeyException
import com.main.mybackend.utils.extractDbColumnNameFromDuplicateKeyErrorMessage

@Component
class UserHandler(private val userService: UserService) {
    suspend fun getUserByUsername(request: ServerRequest): ServerResponse {
        val username = request.queryParamOrNull(name = "username") ?: ""

        val user = userService.getUserByUsername(username)

        return ServerResponse.ok().bodyValueAndAwait(user)
    }

    suspend fun getUsersByFirstName(request: ServerRequest): ServerResponse {
        val firstName = request.queryParamOrNull(name = "firstName")
        val limit = request.queryParamOrNull(name = "limit")?.toInt() ?: 10
        val page = request.queryParamOrNull(name = "page")?.toInt() ?: 0
        var users: Flow<UserDto> = emptyFlow()

        if (!firstName.isNullOrEmpty())
            users = userService.getUsersByFirstName(firstName, limit, page)

        return ServerResponse.ok().bodyAndAwait(users)
    }

    suspend fun getAllUsers(request: ServerRequest): ServerResponse {
        val limit = request.queryParamOrNull(name = "limit")?.toInt() ?: 10
        val page = request.queryParamOrNull(name = "page")?.toInt() ?: 0

        val users = userService.getAllUsers(limit, page)

        return ServerResponse.ok().bodyAndAwait(users)
    }

    suspend fun createUser(request: ServerRequest): ServerResponse {
        try {
            val user = request.awaitBody<User>()

            val savedUser = userService.save(user)

            return ServerResponse.ok().bodyValueAndAwait(savedUser)
        } catch (exception: Exception) {
            if (exception is CancellationException) {
                currentCoroutineContext().ensureActive()
            }

            var errorMessage = "Something went wrong"

            when (exception) {
                is DuplicateKeyException -> errorMessage = "User already exists"
            }

            return ServerResponse.badRequest().bodyValueAndAwait(mapOf("error" to errorMessage))
        }
    }

    suspend fun patchUser(request: ServerRequest): ServerResponse {
        try {
            val uuid = request.pathVariableOrNull("uuid") ?: return ServerResponse.badRequest().bodyValueAndAwait(
                mapOf("error" to "Invalid Id")
            )

            val user = request.awaitBody<PartialUser>()

            val updatedUser = userService.updateUser(uuid, user)

            return ServerResponse.ok().bodyValueAndAwait(updatedUser)
        } catch (exception: Exception) {
            if (exception is CancellationException) {
                currentCoroutineContext().ensureActive()
            }

            var errorMessage = exception.message

            when (exception) {
                is DuplicateKeyException -> {
                    errorMessage = extractDbColumnNameFromDuplicateKeyErrorMessage(errorMessage)
                }
            }

            return ServerResponse.badRequest().bodyValueAndAwait(mapOf("error" to errorMessage))
        }
    }

    suspend fun deleteUser(request: ServerRequest): ServerResponse {
        val uuid = request.pathVariableOrNull("uuid") ?: return ServerResponse.badRequest().bodyValueAndAwait(
            mapOf("error" to "Invalid Id")
        )

        userService.deleteUser(uuid)

        return ServerResponse.noContent().buildAndAwait()
    }
}