import java.io.ByteArrayInputStream;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.HexFormat;

// Permanent identity from release-checksums:74369.json, independent of upgrade selection.
class VerifyReleaseKey {
    private static final String PIN = "c5684f539f2f673c8a6ebc5b857a90c3dff5252a78a8939967431eb3882cf457";

    private static String required(String suffix) {
        String value = System.getenv("NABDH_RELEASE_" + suffix);
        if (value == null || value.isBlank()) throw new IllegalArgumentException();
        return value;
    }

    public static void main(String[] args) {
        try {
            String configured = required("CERT_SHA256").replaceAll("[:\\s]", "");
            if (!PIN.equalsIgnoreCase(configured)) throw new GeneralSecurityException();
            byte[] bytes = Base64.getDecoder().decode(required("KEYSTORE_B64").replaceAll("\\s", ""));
            KeyStore store = KeyStore.getInstance("JKS"); // JDK dual JKS/PKCS12 reader
            store.load(new ByteArrayInputStream(bytes), required("STORE_PASSWORD").toCharArray());
            String alias = required("KEY_ALIAS");
            X509Certificate cert = (X509Certificate) store.getCertificate(alias);
            cert.checkValidity();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
            if (!PIN.equals(HexFormat.of().formatHex(digest))) throw new GeneralSecurityException();

            PrivateKey key = (PrivateKey) store.getKey(alias, required("KEY_PASSWORD").toCharArray());
            byte[] challenge = new byte[32];
            new SecureRandom().nextBytes(challenge);
            Signature proof = Signature.getInstance("SHA256withRSA");
            proof.initSign(key);
            proof.update(challenge);
            byte[] signature = proof.sign();
            proof.initVerify(cert);
            proof.update(challenge);
            if (!proof.verify(signature)) throw new GeneralSecurityException();
            System.out.println("PASS: valid 74369 signing certificate and matching private key.");
        } catch (Exception failure) {
            System.err.println("Release signing identity check failed. Check the five release secrets and certificate validity.");
            System.exit(1);
        }
    }
}
