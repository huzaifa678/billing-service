package com.project.billing.domain.webhook;

import java.util.Objects;
import java.util.UUID;

/** Value object identifying a single webhook delivery attempt record. */
public record WebhookDeliveryId(UUID value) {

    public WebhookDeliveryId {
        Objects.requireNonNull(value, "webhook delivery id must not be null");
    }

    public static WebhookDeliveryId of(UUID value) {
        return new WebhookDeliveryId(value);
    }

    public static WebhookDeliveryId of(String value) {
        return new WebhookDeliveryId(UUID.fromString(value));
    }

    /** A fresh identity for a newly scheduled delivery. */
    public static WebhookDeliveryId newId() {
        return new WebhookDeliveryId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
