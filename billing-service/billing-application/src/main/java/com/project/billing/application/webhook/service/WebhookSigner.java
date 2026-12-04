package com.project.billing.application.webhook.service;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

/**
 * Computes the HMAC-SHA256 signature a subscriber uses to verify a webhook is genuine and unmodified.
 * The signed value is {@code "<timestamp>.<payload>"} (the timestamp is bound in so a captured body
 * cannot be replayed with a new time), keyed by the endpoint's signing secret. Pure and
 * deterministic — no I/O — so it lives in the application layer rather than behind a port.
 */
@Component
public class WebhookSigner {

    private static final String ALGORITHM = "HmacSHA256";

    /** Returns the lowercase hex HMAC-SHA256 of {@code timestamp + "." + payload} under {@code secret}. */
    public String sign(String secret, long timestamp, String payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            byte[] signature = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(signature);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("failed to sign webhook payload", e);
        }
    }
}
