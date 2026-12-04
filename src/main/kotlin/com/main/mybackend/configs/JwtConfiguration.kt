package com.main.mybackend.configs

import com.main.mybackend.jwt.MlDsaJwtEncoder
import com.main.mybackend.jwt.MlDsaKeys
import com.main.mybackend.jwt.MlDsaReactiveJwtDecoder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import java.security.KeyPair

/**
 * Post-quantum JWTs: an ML-DSA (FIPS 204) private key signs access tokens and its public key
 * validates bearer tokens. The parameter set (ML-DSA-44/65/87) comes from the configured keys.
 */
@Configuration
class JwtConfiguration(private val authProperties: AuthProperties) {

    private val keyPair: KeyPair by lazy {
        MlDsaKeys.loadKeyPair(authProperties.jwtPrivateKey, authProperties.jwtPublicKey)
    }

    @Bean
    fun jwtDecoder(): ReactiveJwtDecoder =
        // Checks exp/nbf (with the default 60s clock skew) and that iss is ours.
        MlDsaReactiveJwtDecoder(keyPair.public, JwtValidators.createDefaultWithIssuer(authProperties.issuer))

    @Bean
    fun jwtEncoder(): JwtEncoder = MlDsaJwtEncoder(keyPair.private)
}
