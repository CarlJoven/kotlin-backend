package com.main.mybackend.routers

import com.main.mybackend.handlers.UserHandler
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.reactive.function.server.coRouter
import org.springframework.web.reactive.function.server.RouterFunction
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.http.MediaType

@Configuration
class UsersRouter(private val userHandler: UserHandler) {

    @Bean
    fun usersRoutes(): RouterFunction<ServerResponse> = coRouter {
        "api".nest {
            "v1".nest {
                "/user".nest {
                    GET(
                        "/getUserByUsername",
                        contentType(MediaType.APPLICATION_JSON),
                        userHandler::getUserByUsername
                    )
                    POST(
                        pattern = "/updateUserPassword",
                        contentType(MediaType.APPLICATION_JSON),
                        userHandler::updateUserPassword
                    )
                    POST(
                        pattern = "/requestPasswordReset",
                        contentType(MediaType.APPLICATION_JSON),
                        userHandler::requestPasswordReset
                    )
                    POST(
                        pattern = "/resetPassword",
                        contentType(MediaType.APPLICATION_JSON),
                        userHandler::resetPassword
                    )
                    POST("", accept(MediaType.APPLICATION_JSON), userHandler::createUser)

                }
                "/user/{uuid}".nest {
                    PATCH("", accept(MediaType.APPLICATION_JSON), userHandler::patchUser)
                    DELETE("", accept(MediaType.APPLICATION_JSON), userHandler::deleteUser)
                }
                "/users".nest {
                    GET("", userHandler::getAllUsers)
                    GET("/getUsersByFirstName", userHandler::getUsersByFirstName)
                }
            }
        }

    }
}