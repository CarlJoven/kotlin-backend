package com.main.mybackend.configs

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.core.io.ClassPathResource
import org.springframework.r2dbc.connection.init.ConnectionFactoryInitializer
import org.springframework.r2dbc.connection.init.ResourceDatabasePopulator
import org.springframework.r2dbc.connection.init.ScriptUtils
import io.r2dbc.spi.ConnectionFactory

@Configuration
class DatabaseConfiguration {

    // Auto-run schema.sql everywhere except prod; prod schema changes should be applied deliberately.
    @Bean
    @Profile("!${Profiles.PROD}")
    fun initializer(connectionFactory: ConnectionFactory): ConnectionFactoryInitializer {
        val initializer = ConnectionFactoryInitializer()
        initializer.setConnectionFactory(connectionFactory)

        // Tells Spring to run schema.sql against your Postgres database on startup.
        // Send the file as one script instead of splitting on ';', which would cut
        // the semicolons inside the plpgsql $$ ... $$ function body apart.
        val populator = ResourceDatabasePopulator(ClassPathResource("schema.sql"))
        populator.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR)
        initializer.setDatabasePopulator(populator)
        return initializer
    }
}
 