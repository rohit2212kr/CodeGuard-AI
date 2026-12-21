package com.codeguard.security;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Verifies GitHub webhook HMAC-SHA256 signatures (X-Hub-Signature-256) in constant time.
 */
@Service
public class WebhookSignatureVerifier {

    private static final String HMAC_SHA256_ALGORITHM = "HmacSHA256";
    private static final String SIGNATURE_PREFIX = "sha256=";

    /**
     * Validates {@code signatureHeader} against the raw UTF-8 payload string and repository secret.
     */
    public boolean verify(String rawPayload, String secret, String signatureHeader) {
        if (rawPayload == null) {
            return false;
        }
        return verify(rawPayload.getBytes(StandardCharsets.UTF_8), secret, signatureHeader);
    }

    /**
     * Validates {@code signatureHeader} against the raw request body bytes and repository secret.
     */
    public boolean verify(byte[] payloadBytes, String secret, String signatureHeader) {
        if (payloadBytes == null || !StringUtils.hasText(secret) || !StringUtils.hasText(signatureHeader)) {
            return false;
        }
        if (!signatureHeader.startsWith(SIGNATURE_PREFIX)) {
            return false;
        }

        String normalizedProvided = SIGNATURE_PREFIX
                + signatureHeader.substring(SIGNATURE_PREFIX.length()).toLowerCase(Locale.ROOT);
        String expectedSignature = SIGNATURE_PREFIX + HexFormat.of().formatHex(computeHmacSha256(payloadBytes, secret));

        return MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                normalizedProvided.getBytes(StandardCharsets.UTF_8)
        );
    }

    private byte[] computeHmacSha256(byte[] payloadBytes, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256_ALGORITHM);
            SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256_ALGORITHM);
            mac.init(secretKey);
            return mac.doFinal(payloadBytes);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to compute HmacSHA256 webhook signature", ex);
        }
    }
}
