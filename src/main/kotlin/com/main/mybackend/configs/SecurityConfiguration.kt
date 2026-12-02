package com.main.mybackend.configs

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity
import org.springframework.security.config.web.server.ServerHttpSecurity
import org.springframework.security.config.web.server.invoke
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException
import org.springframework.security.web.server.SecurityWebFilterChain
import org.springframework.security.web.server.ServerAuthenticationEntryPoint
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers.pathMatchers
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.reactive.CorsConfigurationSource
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono

/**
 * Stateless security: every request is authenticated by its `Authorization: Bearer <jwt>` header,
 * nothing is kept in a session. Login/refresh/logout live in AuthHandler and are public here.
 */
@Configuration
@EnableWebFluxSecurity
class SecurityConfiguration(private val authProperties: AuthProperties) {

    @Bean
    fun securityWebFilterChain(http: ServerHttpSecurity, jwtDecoder: ReactiveJwtDecoder): SecurityWebFilterChain {
        val entryPoint = jsonAuthenticationEntryPoint()

        return http {
            // Bearer-token routes are not cookie-authenticated, so CSRF does not apply to them. The only routes
            // that read a cookie (/api/v1/auth/refresh, /logout) rely on SameSite=Strict + POST instead.
            csrf { disable() }
            httpBasic { disable() }
            formLogin { disable() }
            logout { disable() }
            cors { configurationSource = corsConfigurationSource() }
            securityContextRepository = NoOpServerSecurityContextRepository.getInstance()

            authorizeExchange {
                authorize(pathMatchers(HttpMethod.OPTIONS, "/**"), permitAll)
                authorize(
                    pathMatchers(
                        HttpMethod.POST,
                        "/api/v1/auth/login",
                        "/api/v1/auth/refresh",
                        "/api/v1/auth/logout"
                    ), permitAll
                )
                // Signup.
                authorize(pathMatchers(HttpMethod.POST, "/api/v1/user"), permitAll)
                // Forgot-password flow (the user cannot log in yet).
                authorize(
                    pathMatchers(
                        HttpMethod.POST,
                        "/api/v1/user/requestPasswordReset",
                        "/api/v1/user/resetPassword"
                    ), permitAll
                )
                authorize(anyExchange, authenticated)
            }

            oauth2ResourceServer {
                jwt { this.jwtDecoder = jwtDecoder }
                authenticationEntryPoint = entryPoint
            }

            exceptionHandling {
                authenticationEntryPoint = entryPoint
                accessDeniedHandler = jsonAccessDeniedHandler()
            }
        }
    }

    // Only used when the SPA runs on another origin of the same site (e.g. app.example.com -> api.example.com).
    private fun corsConfigurationSource(): CorsConfigurationSource {
        val source = UrlBasedCorsConfigurationSource()
        if (authProperties.allowedOrigins.isNotEmpty()) {
            val config = CorsConfiguration().apply {
                allowedOrigins = authProperties.allowedOrigins
                allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                allowedHeaders = listOf(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE)
                allowCredentials = true // the refresh cookie
                maxAge = 3600
            }
            source.registerCorsConfiguration("/**", config)
        }
        return source
    }

    // 401 with a JSON body (same {"error": ...} shape as the handlers) and an RFC 6750 WWW-Authenticate header.
    private fun jsonAuthenticationEntryPoint() = ServerAuthenticationEntryPoint { exchange, exception ->
        val challenge = if (exception is InvalidBearerTokenException) {
            """Bearer error="invalid_token""""
        } else {
            "Bearer"
        }
        exchange.response.headers.set(HttpHeaders.WWW_AUTHENTICATE, challenge)
        writeError(exchange, HttpStatus.UNAUTHORIZED, "Unauthorized")
    }

    private fun jsonAccessDeniedHandler() = ServerAccessDeniedHandler { exchange, _ ->
        writeError(exchange, HttpStatus.FORBIDDEN, "Forbidden")
    }

    private fun writeError(exchange: ServerWebExchange, status: HttpStatus, message: String): Mono<Void> {
        val response = exchange.response
        response.statusCode = status
        response.headers.contentType = MediaType.APPLICATION_JSON
        val body = response.bufferFactory().wrap("""{"error":"$message"}""".toByteArray(Charsets.UTF_8))
        return response.writeWith(Mono.just(body))
    }
}
