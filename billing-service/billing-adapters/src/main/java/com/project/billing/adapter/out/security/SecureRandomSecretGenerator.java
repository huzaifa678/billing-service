package com.project.billing.adapter.out.security;

import com.project.billing.application.webhook.port.out.SecretGeneratorPort;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * {@link SecretGeneratorPort} backed by {@link SecureRandom}. Produces a {@code whsec_}-prefixed,
 * URL-safe base64 secret of 32 random bytes (256 bits) — enough entropy for HMAC-SHA256 signing.
 */
@Component
public class SecureRandomSecretGenerator implements SecretGeneratorPort {

    private static final int SECRET_BYTES = 32;
    private static final String PREFIX = "whsec_";

    private final SecureRandom random = new SecureRandom();
    private final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();

    @Override
    public String generate() {
        byte[] bytes = new byte[SECRET_BYTES];
        random.nextBytes(bytes);
        return PREFIX + encoder.encodeToString(bytes);
    }
}
