package com.main.mybackend.jwt

import com.nimbusds.jose.util.Base64URL
import com.nimbusds.jose.util.JSONObjectUtils
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtEncodingException
import java.net.URL
import java.security.PrivateKey
import java.security.Signature
import java.time.Instant

/**
 * Issues compact JWS tokens signed with ML-DSA (FIPS 204), a post-quantum signature scheme.
 *
 * Nimbus (behind Spring's `NimbusJwtEncoder`) has no ML-DSA support, so the token is assembled here
 * and signed with the JDK provider. `alg` is the parameter set name (`ML-DSA-65` etc.), as registered
 * for JOSE by draft-ietf-cose-dilithium. The header is fixed, so callers pass claims only
 * (`JwtEncoderParameters.from(claims)`).
 */
class MlDsaJwtEncoder(private val privateKey: PrivateKey) : JwtEncoder {

    val algorithm: String = MlDsaKeys.parameterSet(privateKey)

    override fun encode(parameters: JwtEncoderParameters): Jwt {
        if (parameters.jwsHeader != null) {
            throw JwtEncodingException("MlDsaJwtEncoder sets its own header; pass claims only")
        }
        val headers = linkedMapOf<String, Any>("alg" to algorithm, "typ" to "JWT")
        val claims = parameters.claims.claims

        val signingInput = "${encodeJson(headers)}.${encodeJson(claims.mapValues { toJsonValue(it.value) })}"
        val signature = try {
            Signature.getInstance("ML-DSA").run {
                initSign(privateKey)
                update(signingInput.toByteArray(Charsets.US_ASCII))
                sign()
            }
        } catch (exception: Exception) {
            throw JwtEncodingException("Failed to sign the JWT", exception)
        }
        val token = "$signingInput.${Base64URL.encode(signature)}"

        return Jwt.withTokenValue(token)
            .headers { it.putAll(headers) }
            .claims { it.putAll(claims) }
            .build()
    }

    private fun encodeJson(map: Map<String, Any?>): String =
        Base64URL.encode(JSONObjectUtils.toJSONString(map)).toString()

    // Registered date claims are NumericDate (seconds since the epoch), per RFC 7519.
    private fun toJsonValue(value: Any?): Any? = when (value) {
        is Instant -> value.epochSecond
        is URL -> value.toExternalForm()
        else -> value
    }
}
