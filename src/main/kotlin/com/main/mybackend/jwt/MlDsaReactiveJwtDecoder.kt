package com.main.mybackend.jwt

import com.nimbusds.jwt.SignedJWT
import org.springframework.security.oauth2.core.OAuth2TokenValidator
import org.springframework.security.oauth2.jwt.BadJwtException
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtValidationException
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import reactor.core.publisher.Mono
import java.security.GeneralSecurityException
import java.security.PublicKey
import java.security.Signature
import java.text.ParseException

/**
 * Verifies ML-DSA-signed bearer tokens (see [MlDsaJwtEncoder]) and then runs [validator] on the claims.
 *
 * Only the `alg` of [publicKey] is accepted, so a token cannot downgrade to another algorithm (or
 * `none`). Failures are [BadJwtException]s, which the resource server turns into a 401.
 */
class MlDsaReactiveJwtDecoder(
    private val publicKey: PublicKey,
    private val validator: OAuth2TokenValidator<Jwt>,
) : ReactiveJwtDecoder {

    private val algorithm = MlDsaKeys.parameterSet(publicKey)

    // Same claim conversion as NimbusReactiveJwtDecoder (NumericDate -> Instant, etc.).
    private val claimSetConverter = MappedJwtClaimSetConverter.withDefaults(emptyMap())

    override fun decode(token: String): Mono<Jwt> = Mono.fromCallable { decodeNow(token) }

    private fun decodeNow(token: String): Jwt {
        val jws = try {
            SignedJWT.parse(token)
        } catch (exception: ParseException) {
            throw BadJwtException("Malformed JWT", exception)
        }
        val header = jws.header
        if (header.algorithm.name != algorithm) throw BadJwtException("Unsupported JWT algorithm")
        if (!header.criticalParams.isNullOrEmpty()) throw BadJwtException("Unsupported critical JWT header")
        if (!verifySignature(jws)) throw BadJwtException("Invalid JWT signature")

        val claims = try {
            claimSetConverter.convert(jws.jwtClaimsSet.claims)
        } catch (exception: Exception) {
            throw BadJwtException("Malformed JWT claims", exception)
        }
        if (claims.isNullOrEmpty()) throw BadJwtException("JWT has no claims")

        val jwt = Jwt.withTokenValue(token)
            .headers { it.putAll(header.toJSONObject()) }
            .claims { it.putAll(claims) }
            .build()

        val result = validator.validate(jwt)
        if (result.hasErrors()) {
            val description = result.errors.firstOrNull { !it.description.isNullOrEmpty() }?.description
                ?: "Invalid JWT"
            throw JwtValidationException(description, result.errors)
        }
        return jwt
    }

    private fun verifySignature(jws: SignedJWT): Boolean = try {
        Signature.getInstance("ML-DSA").run {
            initVerify(publicKey)
            update(jws.signingInput)
            verify(jws.signature.decode())
        }
    } catch (_: GeneralSecurityException) {
        false
    }
}
