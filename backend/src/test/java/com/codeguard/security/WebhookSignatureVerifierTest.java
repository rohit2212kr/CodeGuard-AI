package com.codeguard.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignatureVerifierTest {

    private static final String SECRET = "super-secret-webhook-key";
    private static final String PAYLOAD = "{\"action\":\"opened\",\"number\":42}";

    private WebhookSignatureVerifier verifier;

    @BeforeEach
    void setUp() {
        verifier = new WebhookSignatureVerifier();
    }

    @Test
    void verifyReturnsTrueForValidSignature() throws Exception {
        String validSignature = computeSignature(PAYLOAD, SECRET);

        assertThat(verifier.verify(PAYLOAD, SECRET, validSignature)).isTrue();
    }

    @Test
    void verifyAcceptsUppercaseHexSignature() throws Exception {
        String validSignature = computeSignature(PAYLOAD, SECRET);
        String uppercaseHex = "sha256=" + validSignature.substring("sha256=".length()).toUpperCase(Locale.ROOT);

        assertThat(verifier.verify(PAYLOAD, SECRET, uppercaseHex)).isTrue();
    }

    @Test
    void verifyReturnsFalseForTamperedPayload() throws Exception {
        String signatureForOriginal = computeSignature(PAYLOAD, SECRET);
        String tamperedPayload = "{\"action\":\"opened\",\"number\":99}";

        assertThat(verifier.verify(tamperedPayload, SECRET, signatureForOriginal)).isFalse();
    }

    @Test
    void verifyReturnsFalseForWrongSecret() throws Exception {
        String signatureWithWrongSecret = computeSignature(PAYLOAD, "wrong-secret");

        assertThat(verifier.verify(PAYLOAD, SECRET, signatureWithWrongSecret)).isFalse();
    }

    @Test
    void verifyReturnsFalseWhenHeaderIsMissingOrMalformed() throws Exception {
        String validHexOnly = computeSignature(PAYLOAD, SECRET).substring("sha256=".length());

        assertThat(verifier.verify(PAYLOAD, SECRET, null)).isFalse();
        assertThat(verifier.verify(PAYLOAD, SECRET, "")).isFalse();
        assertThat(verifier.verify(PAYLOAD, SECRET, validHexOnly)).isFalse();
        assertThat(verifier.verify(PAYLOAD, SECRET, "sha1=deadbeef")).isFalse();
    }

    @Test
    void verifyReturnsFalseWhenSecretOrPayloadIsMissing() throws Exception {
        String validSignature = computeSignature(PAYLOAD, SECRET);

        assertThat(verifier.verify((String) null, SECRET, validSignature)).isFalse();
        assertThat(verifier.verify(PAYLOAD, null, validSignature)).isFalse();
        assertThat(verifier.verify(PAYLOAD, "   ", validSignature)).isFalse();
    }

    private String computeSignature(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        return "sha256=" + HexFormat.of().formatHex(digest);
    }
}
