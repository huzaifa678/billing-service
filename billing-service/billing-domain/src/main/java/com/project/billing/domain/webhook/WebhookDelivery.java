package com.project.billing.domain.webhook;

import com.project.billing.domain.shared.CustomerId;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A single outbound webhook delivery: the signed JSON body to POST to one endpoint for one invoice
 * event, plus its delivery state. Created {@link WebhookDeliveryStatus#PENDING} when the ingestion
 * consumer matches an invoice event to a subscribed endpoint; the delivery worker drives the HTTP
 * attempt and the state transitions.
 *
 * <p>{@code sourceEventId} is the id of the originating billing event (carried on the Kafka record).
 * It makes delivery creation idempotent under at-least-once consumption: redelivering the same event
 * must not enqueue a second POST to the same endpoint (enforced by a unique {@code (source_event_id,
 * endpoint_id)} constraint on the store).
 *
 * <p>Plain mutable aggregate state (not event-sourced) like {@link WebhookEndpoint}, a delivery is
 * operational state, so it is persisted directly.
 */
public class WebhookDelivery {

    private final WebhookDeliveryId id;
    private final WebhookEndpointId endpointId;
    private final CustomerId customerId;
    private final WebhookEventType eventType;
    private final UUID sourceEventId;
    private final String payload;
    private WebhookDeliveryStatus status;
    private int attempts;
    private Instant nextAttemptAt;
    private String lastError;
    private final Instant createdAt;
    private Instant updatedAt;

    private WebhookDelivery(
            WebhookDeliveryId id,
            WebhookEndpointId endpointId,
            CustomerId customerId,
            WebhookEventType eventType,
            UUID sourceEventId,
            String payload,
            WebhookDeliveryStatus status,
            int attempts,
            Instant nextAttemptAt,
            String lastError,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.endpointId = Objects.requireNonNull(endpointId, "endpointId");
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.sourceEventId = Objects.requireNonNull(sourceEventId, "sourceEventId");
        this.payload = Objects.requireNonNull(payload, "payload");
        this.status = Objects.requireNonNull(status, "status");
        this.attempts = attempts;
        this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt, "nextAttemptAt");
        this.lastError = lastError;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    /** Schedule a new delivery, due immediately and awaiting its first attempt. */
    public static WebhookDelivery schedule(
            WebhookDeliveryId id,
            WebhookEndpointId endpointId,
            CustomerId customerId,
            WebhookEventType eventType,
            UUID sourceEventId,
            String payload,
            Instant now
    ) {
        return new WebhookDelivery(id, endpointId, customerId, eventType, sourceEventId, payload,
                WebhookDeliveryStatus.PENDING, 0, now, null, now, now);
    }

    /** Rehydrate from storage without re-running scheduling. */
    public static WebhookDelivery reconstitute(
            WebhookDeliveryId id,
            WebhookEndpointId endpointId,
            CustomerId customerId,
            WebhookEventType eventType,
            UUID sourceEventId,
            String payload,
            WebhookDeliveryStatus status,
            int attempts,
            Instant nextAttemptAt,
            String lastError,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new WebhookDelivery(id, endpointId, customerId, eventType, sourceEventId, payload,
                status, attempts, nextAttemptAt, lastError, createdAt, updatedAt);
    }

    /** The endpoint acknowledged the delivery; mark it terminal. */
    public void markDelivered(Instant now) {
        this.status = WebhookDeliveryStatus.DELIVERED;
        this.lastError = null;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    /**
     * Record a failed attempt that will be retried: increments the attempt count, remains
     * {@link WebhookDeliveryStatus#PENDING}, and defers the next attempt to {@code nextAttemptAt}.
     */
    public void recordRetryableFailure(String error, Instant nextAttemptAt, Instant now) {
        this.attempts++;
        this.status = WebhookDeliveryStatus.PENDING;
        this.lastError = error;
        this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt, "nextAttemptAt");
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    /** Record the final failed attempt: the retry budget is exhausted, so park it as dead. */
    public void markDead(String error, Instant now) {
        this.attempts++;
        this.status = WebhookDeliveryStatus.DEAD;
        this.lastError = error;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public WebhookDeliveryId id() {
        return id;
    }

    public WebhookEndpointId endpointId() {
        return endpointId;
    }

    public CustomerId customerId() {
        return customerId;
    }

    public WebhookEventType eventType() {
        return eventType;
    }

    public UUID sourceEventId() {
        return sourceEventId;
    }

    public String payload() {
        return payload;
    }

    public WebhookDeliveryStatus status() {
        return status;
    }

    public int attempts() {
        return attempts;
    }

    public Instant nextAttemptAt() {
        return nextAttemptAt;
    }

    public String lastError() {
        return lastError;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
