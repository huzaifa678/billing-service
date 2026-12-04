package com.project.billing.application.webhook.service;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class WebhookSignerTest {

    private final WebhookSigner signer = new WebhookSigner();

    private static String referenceHmac(String secret, String signedPayload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void signs_timestampDotPayload_withHmacSha256Hex() throws Exception {
        String payload = "{\"type\":\"invoice.paid\"}";
        // Pins the signing contract subscribers verify against: HMAC-SHA256 of "<timestamp>.<payload>".
        String expected = referenceHmac("whsec_test", "1700000000." + payload);

        String actual = signer.sign("whsec_test", 1700000000L, payload);

        assertEquals(expected, actual);
        assertEquals(64, actual.length()); // 32-byte digest, hex-encoded
    }

    @Test
    void signatureChangesWithSecretTimestampAndPayload() {
        String base = signer.sign("whsec_a", 1700000000L, "{}");
        assertNotEquals(base, signer.sign("whsec_b", 1700000000L, "{}"));
        assertNotEquals(base, signer.sign("whsec_a", 1700000001L, "{}"));
        assertNotEquals(base, signer.sign("whsec_a", 1700000000L, "{ }"));
    }
}
