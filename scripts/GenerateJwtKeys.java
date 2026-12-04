import java.security.KeyPairGenerator;
import java.util.Base64;

/**
 * Prints a fresh ML-DSA key pair for JWT signing as .env lines (base64 DER: PKCS#8 / X.509).
 *
 * Run with JDK 24+ (no compilation needed):
 *   java scripts/GenerateJwtKeys.java              # ML-DSA-65 (default)
 *   java scripts/GenerateJwtKeys.java ML-DSA-87    # or ML-DSA-44
 */
public class GenerateJwtKeys {
    public static void main(String[] args) throws Exception {
        String parameterSet = args.length > 0 ? args[0] : "ML-DSA-65";
        var keyPair = KeyPairGenerator.getInstance(parameterSet).generateKeyPair();
        var base64 = Base64.getEncoder();
        System.out.println("JWT_PRIVATE_KEY=" + base64.encodeToString(keyPair.getPrivate().getEncoded()));
        System.out.println("JWT_PUBLIC_KEY=" + base64.encodeToString(keyPair.getPublic().getEncoded()));
    }
}
