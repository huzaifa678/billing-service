package com.project.billing.domain.webhook;

import java.util.Objects;
import java.util.UUID;

/** Value object identifying a registered webhook endpoint. */
public record WebhookEndpointId(UUID value) {

    public WebhookEndpointId {
        Objects.requireNonNull(value, "webhook endpoint id must not be null");
    }

    public static WebhookEndpointId of(UUID value) {
        return new WebhookEndpointId(value);
    }

    public static WebhookEndpointId of(String value) {
        return new WebhookEndpointId(UUID.fromString(value));
    }

    /** A fresh identity for a newly registered endpoint. */
    public static WebhookEndpointId newId() {
        return new WebhookEndpointId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
