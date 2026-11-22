package com.main.mybackend.configs

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.core.io.ClassPathResource
import org.springframework.core.io.Resource
import org.springframework.r2dbc.connection.init.ConnectionFactoryInitializer
import org.springframework.r2dbc.connection.init.ResourceDatabasePopulator
import org.springframework.r2dbc.connection.init.ScriptUtils
import io.r2dbc.spi.ConnectionFactory

@Configuration
class DatabaseConfiguration {

    // Auto-run the schema everywhere except prod; prod schema changes should be applied deliberately.
    @Bean
    @Profile("!${Profiles.PROD}")
    fun initializer(connectionFactory: ConnectionFactory): ConnectionFactoryInitializer {
        val initializer = ConnectionFactoryInitializer()
        initializer.setConnectionFactory(connectionFactory)

        // Runs every file listed in db/master.sql, in order, against Postgres on startup.
        // Send each file as one script instead of splitting on ';', which would cut
        // the semicolons inside the plpgsql $$ ... $$ function bodies apart.
        val populator = ResourceDatabasePopulator(*schemaScripts(ClassPathResource(MASTER_SCRIPT)))
        populator.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR)
        initializer.setDatabasePopulator(populator)
        return initializer
    }

    companion object {
        const val MASTER_SCRIPT = "db/master.sql"

        // psql's "include relative to this file"; R2DBC can't run it, so the includes are resolved here.
        private val INCLUDE = Regex("""^\\ir\s+(\S+)\s*$""")

        /** Resolves the `\ir` lines in [master] to resources, relative to the master file, in order. */
        fun schemaScripts(master: Resource): Array<Resource> {
            val scripts = master.inputStream.bufferedReader().useLines { lines ->
                lines.mapNotNull { INCLUDE.matchEntire(it.trim())?.groupValues?.get(1) }
                    .map { path -> master.createRelative(path) }
                    .toList()
            }

            scripts.firstOrNull { !it.exists() }?.let {
                throw IllegalStateException("$MASTER_SCRIPT includes a missing file: ${it.description}")
            }
            check(scripts.isNotEmpty()) { "$MASTER_SCRIPT has no \\ir includes" }

            return scripts.toTypedArray()
        }
    }
}
