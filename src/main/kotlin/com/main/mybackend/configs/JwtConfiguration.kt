package com.main.mybackend.configs

import com.nimbusds.jose.jwk.source.ImmutableSecret
import com.nimbusds.jose.proc.SecurityContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** HS256 encoder (issues access tokens) and decoder (validates bearer tokens) sharing one secret key. */
@Configuration
class JwtConfiguration(private val authProperties: AuthProperties) {

    private val secretKey: SecretKey by lazy {
        val bytes = try {
            Base64.getDecoder().decode(authProperties.jwtSecret.trim())
        } catch (exception: IllegalArgumentException) {
            throw IllegalStateException("app.auth.jwt-secret (JWT_SECRET) must be base64", exception)
        }
        check(bytes.size >= 32) { "app.auth.jwt-secret (JWT_SECRET) must decode to at least 32 bytes for HS256" }
        SecretKeySpec(bytes, "HmacSHA256")
    }

    @Bean
    fun jwtDecoder(): ReactiveJwtDecoder {
        val decoder = NimbusReactiveJwtDecoder.withSecretKey(secretKey)
            .macAlgorithm(MacAlgorithm.HS256)
            .build()
        // Checks exp/nbf (with the default 60s clock skew) and that iss is ours.
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(authProperties.issuer))
        return decoder
    }

    @Bean
    fun jwtEncoder(): JwtEncoder = NimbusJwtEncoder(ImmutableSecret<SecurityContext>(secretKey))
}
