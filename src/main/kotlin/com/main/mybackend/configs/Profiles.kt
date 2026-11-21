package com.main.mybackend.configs

/**
 * Spring profile names. `const val` so they can be used in annotations,
 * e.g. `@Profile(Profiles.DEV)` or `@Profile("!${Profiles.PROD}")`.
 */
object Profiles {
    const val DEV = "dev"
    const val STAGING = "staging"
    const val PROD = "prod"
}
