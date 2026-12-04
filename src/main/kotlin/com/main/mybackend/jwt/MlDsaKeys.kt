package com.main.mybackend.jwt

import java.security.AsymmetricKey
import java.security.GeneralSecurityException
import java.security.Key
import java.security.KeyFactory
import java.security.KeyPair
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.NamedParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Loads ML-DSA (FIPS 204) keys for JWT signing with the JDK's built-in provider (JEP 497).
 *
 * Keys are DER, given either as PEM or as bare base64 on one line (easier in `.env`): the private key
 * as PKCS#8, the public key as X.509 SubjectPublicKeyInfo. Generate a pair with
 * `java scripts/GenerateJwtKeys.java`.
 */
object MlDsaKeys {

    /** ML-DSA parameter sets accepted for JWT signing; also the JOSE `alg` names (draft-ietf-cose-dilithium). */
    val SUPPORTED_PARAMETER_SETS = setOf("ML-DSA-44", "ML-DSA-65", "ML-DSA-87")

    /**
     * Parses both keys and checks that they form a pair, so a misconfigured deployment fails at
     * startup instead of issuing tokens nobody can verify.
     */
    fun loadKeyPair(privateKey: String, publicKey: String): KeyPair {
        val private = privateKey(privateKey)
        val public = publicKey(publicKey)
        val privateSet = parameterSet(private)
        val publicSet = parameterSet(public)
        check(privateSet == publicSet) {
            "JWT_PRIVATE_KEY is $privateSet but JWT_PUBLIC_KEY is $publicSet; they must be the same key pair"
        }
        check(isPair(private, public)) { "JWT_PRIVATE_KEY and JWT_PUBLIC_KEY are not the same key pair" }
        return KeyPair(public, private)
    }

    fun privateKey(value: String): PrivateKey = parse("JWT_PRIVATE_KEY (app.auth.jwt-private-key)", value) {
        KeyFactory.getInstance("ML-DSA").generatePrivate(PKCS8EncodedKeySpec(it))
    }

    fun publicKey(value: String): PublicKey = parse("JWT_PUBLIC_KEY (app.auth.jwt-public-key)", value) {
        KeyFactory.getInstance("ML-DSA").generatePublic(X509EncodedKeySpec(it))
    }

    /** `ML-DSA-44`, `ML-DSA-65` or `ML-DSA-87`, read from the key itself. */
    fun parameterSet(key: Key): String {
        val name = ((key as? AsymmetricKey)?.params as? NamedParameterSpec)?.name
        check(name in SUPPORTED_PARAMETER_SETS) {
            "JWT key must be ML-DSA-44, ML-DSA-65 or ML-DSA-87, got ${name ?: key.algorithm}"
        }
        return name!!
    }

    private fun isPair(privateKey: PrivateKey, publicKey: PublicKey): Boolean {
        val probe = "mybackend-jwt-key-check".toByteArray()
        val signature = Signature.getInstance("ML-DSA").run {
            initSign(privateKey)
            update(probe)
            sign()
        }
        return Signature.getInstance("ML-DSA").run {
            initVerify(publicKey)
            update(probe)
            verify(signature)
        }
    }

    private fun <K : Key> parse(property: String, value: String, toKey: (ByteArray) -> K): K {
        check(value.isNotBlank()) { "$property is not set; generate a pair with: java scripts/GenerateJwtKeys.java" }
        val der = try {
            Base64.getDecoder().decode(stripPem(value))
        } catch (exception: IllegalArgumentException) {
            throw IllegalStateException("$property must be PEM or base64", exception)
        }
        return try {
            toKey(der)
        } catch (exception: GeneralSecurityException) {
            throw IllegalStateException("$property is not a valid ML-DSA key", exception)
        }
    }

    private fun stripPem(value: String): String =
        value.lineSequence()
            .filterNot { it.trimStart().startsWith("-----") }
            .joinToString("")
            .filterNot(Char::isWhitespace)
}
