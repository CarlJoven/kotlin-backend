package com.main.mybackend.configs

import com.main.mybackend.repositories.UsersRepository
import com.main.mybackend.utils.DEFAULT_SEED_USER_COUNT
import com.main.mybackend.utils.seedUsers
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile

/**
 * Seeds `auth.users` with fake data on startup. Off by default; enable with
 * `app.seed.enabled=true` (never runs under the prod profile).
 * `app.seed.users.count` is the target row count (default 50); raise it to add more.
 */
@Configuration
@Profile("!${Profiles.PROD}")
@ConditionalOnProperty(prefix = "app.seed", name = ["enabled"], havingValue = "true")
class SeedConfiguration {

    private val log = LoggerFactory.getLogger(javaClass)

    // Runs after the context is ready, so the db/master.sql schema has already been applied.
    @Bean
    fun userSeeder(
        usersRepository: UsersRepository,
        @Value($$"${app.seed.users.count:$$DEFAULT_SEED_USER_COUNT}") targetCount: Int,
    ) = ApplicationRunner {
        val inserted = runBlocking { seedUsers(usersRepository, targetCount) }
        log.info("Seeded {} fake users (target {})", inserted, targetCount)
    }
}
