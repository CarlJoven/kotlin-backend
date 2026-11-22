package com.main.mybackend.configs

import com.main.mybackend.repositories.UsersRepository
import com.main.mybackend.utils.DEFAULT_PASSWORD_BACKFILL_BATCH_SIZE
import com.main.mybackend.utils.backfillMissingPasswords
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile

/**
 * On startup, gives every user in `auth.users` whose password is NULL the hash of a
 * random temporary password. Off by default; enable with `app.password-backfill.enabled=true`
 * (never runs under the prod profile). `app.password-backfill.batch-size` sets how many
 * rows are processed per batch (default 100).
 */
@Configuration
@Profile("!${Profiles.PROD}")
@ConditionalOnProperty(prefix = "app.password-backfill", name = ["enabled"], havingValue = "true")
class PasswordBackfillConfiguration {

    private val log = LoggerFactory.getLogger(javaClass)

    @Bean
    fun passwordBackfiller(
        usersRepository: UsersRepository,
        @Value($$"${app.password-backfill.batch-size:$$DEFAULT_PASSWORD_BACKFILL_BATCH_SIZE}") batchSize: Int,
    ) = ApplicationRunner {
        val updated = runBlocking { backfillMissingPasswords(usersRepository, batchSize) }
        log.info("Set temporary passwords for {} users without a password", updated)
    }
}
