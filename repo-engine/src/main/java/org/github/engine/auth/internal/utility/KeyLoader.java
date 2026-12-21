package org.github.engine.auth.internal.utility;

import lombok.Builder;
import org.github.engine.shared.properties.KeyProperties;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

public final class KeyLoader {

    private static final String RSA = "RSA";
    private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";
    private static final int MIN_RSA_KEY_BITS = 2048;

    private KeyLoader() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static KeyPair load(final KeyProperties properties) {
        final PrivateKey privateKey = loadPrivateKey(properties.privateKeyPath());
        final PublicKey publicKey = loadPublicKey(properties.publicKeyPath());
        validateKeyStrength(publicKey);
        validateKeyPair(privateKey, publicKey);
        return KeyPair.builder()
                .privateKey(privateKey)
                .publicKey(publicKey)
                .build();
    }

    private static PrivateKey loadPrivateKey(final String path) {
        try {
            final byte[] encoded = decodePem(readPem(path), "PRIVATE KEY");
            return KeyFactory.getInstance(RSA).generatePrivate(new PKCS8EncodedKeySpec(encoded));
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to load JWT RSA private key: " + path, ex);
        }
    }

    private static PublicKey loadPublicKey(final String path) {
        try {
            final byte[] encoded = decodePem(readPem(path), "PUBLIC KEY");
            return KeyFactory.getInstance(RSA).generatePublic(new X509EncodedKeySpec(encoded));
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to load JWT RSA public key: " + path, ex);
        }
    }

    private static void validateKeyStrength(final PublicKey publicKey) {
        if (publicKey instanceof RSAPublicKey rsaPublicKey
                && rsaPublicKey.getModulus().bitLength() < MIN_RSA_KEY_BITS) {
            throw new IllegalStateException("JWT RSA key must be at least " + MIN_RSA_KEY_BITS + " bits.");
        }
    }

    private static void validateKeyPair(final PrivateKey privateKey, final PublicKey publicKey) {
        try {
            final byte[] data = "jwt-rsa-validation".getBytes(StandardCharsets.UTF_8);
            final Signature signer = Signature.getInstance(SIGNATURE_ALGORITHM);
            signer.initSign(privateKey);
            signer.update(data);
            final byte[] signature = signer.sign();
            final Signature verifier = Signature.getInstance(SIGNATURE_ALGORITHM);
            verifier.initVerify(publicKey);
            verifier.update(data);
            if (!verifier.verify(signature)) {
                throw new IllegalStateException("JWT RSA public and private keys do not match.");
            }
        } catch (final IllegalStateException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("JWT RSA key pair validation failed.", ex);
        }
    }

    private static byte[] decodePem(final String pem, final String type) {
        final String begin = "-----BEGIN " + type + "-----";
        final String end = "-----END " + type + "-----";
        if (!pem.contains(begin) || !pem.contains(end)) {
            throw new IllegalArgumentException("Invalid PEM format.");
        }
        final String content = pem
                .replace(begin, "")
                .replace(end, "")
                .replaceAll("\\s", "");
        if (content.isBlank()) {
            throw new IllegalArgumentException("PEM content is empty.");
        }
        return Base64.getDecoder().decode(content);
    }

    private static String readPem(final String location) throws IOException {
        if (location == null || location.isBlank()) {
            throw new IllegalStateException("JWT RSA key path must not be empty.");
        }
        if (location.startsWith("classpath:")) {
            final String resource = location.substring("classpath:".length());
            try (InputStream input = KeyLoader.class.getClassLoader().getResourceAsStream(resource)) {
                if (input == null) {
                    throw new IOException("PEM resource not found: " + resource);
                }
                return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return Files.readString(Path.of(location), StandardCharsets.UTF_8);
    }

    @Builder
    public record KeyPair(PrivateKey privateKey, PublicKey publicKey) {
    }
}
