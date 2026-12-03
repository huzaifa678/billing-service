package com.project.billing.domain.webhook;

import java.util.Arrays;

/**
 * The invoice lifecycle facts a customer can subscribe a webhook endpoint to. Each maps to the
 * external event name carried in the webhook payload's {@code type} field (and mirrors the
 * {@code billing.invoice.*} Kafka topic the delivery pipeline consumes).
 */
public enum WebhookEventType {

    INVOICE_CREATED("invoice.created"),
    INVOICE_ACTIVATED("invoice.activated"),
    INVOICE_PAID("invoice.paid"),
    INVOICE_FAILED("invoice.failed");

    private final String eventName;

    WebhookEventType(String eventName) {
        this.eventName = eventName;
    }

    /** The dotted event name exposed to subscribers (e.g. {@code invoice.paid}). */
    public String eventName() {
        return eventName;
    }

    public static WebhookEventType fromEventName(String eventName) {
        return Arrays.stream(values())
                .filter(type -> type.eventName.equals(eventName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown webhook event name: " + eventName));
    }
}
