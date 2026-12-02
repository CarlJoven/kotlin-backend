package com.main.mybackend.services

import com.main.mybackend.configs.Profiles
import com.main.mybackend.models.User
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component

/**
 * Delivers a password reset link to a user. Replace the implementations below with real
 * delivery (e.g. an email sender) before relying on the reset flow in production.
 */
interface PasswordResetNotifier {
    suspend fun sendResetLink(user: User, resetLink: String)
}

/** Local/staging: logs the link so the flow can be tested without an email provider. */
@Component
@Profile("!${Profiles.PROD}")
class LoggingPasswordResetNotifier : PasswordResetNotifier {
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun sendResetLink(user: User, resetLink: String) {
        log.info("Password reset link for {} <{}>: {}", user.username, user.email, resetLink)
    }
}

/**
 * Production placeholder: never logs the link (it grants account access), so resets cannot
 * complete until real delivery is wired in.
 */
@Component
@Profile(Profiles.PROD)
class UnconfiguredPasswordResetNotifier : PasswordResetNotifier {
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun sendResetLink(user: User, resetLink: String) {
        log.warn("Password reset requested for user {} but no delivery is configured", user.userId)
    }
}
