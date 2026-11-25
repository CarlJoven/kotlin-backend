package com.main.mybackend.handlers

import com.main.mybackend.configs.AuthProperties
import com.main.mybackend.services.AuthService
import com.main.mybackend.services.AuthTokens
import com.main.mybackend.services.TokenService
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.server.ServerRequest
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.awaitBody
import org.springframework.web.reactive.function.server.bodyValueAndAwait
import org.springframework.web.reactive.function.server.buildAndAwait
import org.springframework.web.server.ServerWebInputException

data class LoginRequest(val username: String, val password: String)

data class TokenResponse(
    val accessToken: String,
    val tokenType: String = "Bearer",
    // Seconds until accessToken expires; refresh a little before this.
    val expiresIn: Long,
)

private fun AuthTokens.toResponse() = TokenResponse(accessToken = accessToken, expiresIn = expiresInSeconds)

/**
 * `/api/v1/auth` endpoints. Client contract (SPA keeps the access token in memory only):
 *
 * 1. On app start / page reload, call `POST /refresh` with `credentials: 'include'`.
 *    200 means logged in (keep `accessToken` in memory); 401 means show the login page.
 * 2. `POST /login` returns the access token in the body and sets the HttpOnly refresh cookie.
 * 3. Send `Authorization: Bearer <accessToken>` on every other API call.
 * 4. Refresh shortly before `expiresIn` elapses and on any 401, once (single-flight), then retry.
 *    Coordinate tabs (Web Locks / BroadcastChannel): refresh tokens are single-use.
 * 5. `POST /logout` revokes the refresh token family and clears the cookie; drop the in-memory token.
 */
@Component
class AuthHandler(
    private val authService: AuthService,
    private val tokenService: TokenService,
    private val authProperties: AuthProperties,
) {
    suspend fun login(request: ServerRequest): ServerResponse {
        val body = try {
            request.awaitBody<LoginRequest>()
        } catch (exception: ServerWebInputException) {
            return ServerResponse.badRequest().bodyValueAndAwait(mapOf("error" to "username and password are required"))
        }

        // Same message for unknown user and wrong password, so usernames cannot be probed.
        val tokens = authService.login(body.username, body.password)
            ?: return unauthorized("Invalid username or password")

        return ok(tokens)
    }

    suspend fun refresh(request: ServerRequest): ServerResponse {
        val tokens = authService.refresh(refreshCookieValue(request))
            ?: return unauthorized("Session expired, please log in again")

        return ok(tokens)
    }

    suspend fun logout(request: ServerRequest): ServerResponse {
        authService.logout(refreshCookieValue(request))

        return ServerResponse.noContent().cookie(tokenService.clearRefreshCookie()).buildAndAwait()
    }

    private fun refreshCookieValue(request: ServerRequest): String? =
        request.cookies().getFirst(authProperties.cookieName)?.value

    private suspend fun ok(tokens: AuthTokens): ServerResponse =
        ServerResponse.ok()
            .cookie(tokenService.refreshCookie(tokens.refreshToken))
            .bodyValueAndAwait(tokens.toResponse())

    // Also clears the cookie, so a dead refresh token is not sent again on every page load.
    private suspend fun unauthorized(message: String): ServerResponse =
        ServerResponse.status(HttpStatus.UNAUTHORIZED)
            .cookie(tokenService.clearRefreshCookie())
            .bodyValueAndAwait(mapOf("error" to message))
}
