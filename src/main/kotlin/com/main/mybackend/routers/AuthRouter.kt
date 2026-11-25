package com.main.mybackend.routers

import com.main.mybackend.handlers.AuthHandler
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.reactive.function.server.RouterFunction
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.coRouter

@Configuration
class AuthRouter(private val authHandler: AuthHandler) {

    // Public routes (see SecurityConfiguration). The refresh cookie is scoped to this path.
    @Bean
    fun authRoutes(): RouterFunction<ServerResponse> = coRouter {
        "api".nest {
            "v1".nest {
                "/auth".nest {
                    POST("/login", authHandler::login)
                    POST("/refresh", authHandler::refresh)
                    POST("/logout", authHandler::logout)
                }
            }
        }
    }
}
