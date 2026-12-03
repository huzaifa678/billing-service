package com.project.billing.application.webhook.port.out;

/**
 * Outbound port for generating a webhook signing secret. Kept behind a port so the domain/service
 * never depends on a specific RNG and tests can supply a deterministic generator.
 */
public interface SecretGeneratorPort {

    /** A new, high-entropy signing secret (opaque string, e.g. {@code whsec_<base64url>}). */
    String generate();
}
