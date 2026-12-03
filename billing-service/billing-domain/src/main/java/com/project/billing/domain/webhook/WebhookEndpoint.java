package com.project.billing.domain.webhook;

import com.project.billing.domain.shared.CustomerId;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * A customer-registered webhook endpoint: where billing should POST invoice events, which events
 * it is subscribed to, and the secret those deliveries are HMAC-signed with. Unlike the invoice
 * aggregate this is plain mutable registry state (not event-sourced) it is configuration, so it
 * is persisted directly.
 *
 * <p>Invariants: the URL must be an absolute HTTPS URL (deliveries carry a signed secret, so plain
 * HTTP is rejected), and an endpoint must subscribe to at least one event type.
 */
public class WebhookEndpoint {

    private final WebhookEndpointId id;
    private final CustomerId customerId;
    private String url;
    private String signingSecret;
    private Set<WebhookEventType> eventTypes;
    private boolean enabled;
    private final Instant createdAt;
    private Instant updatedAt;

    private WebhookEndpoint(
            WebhookEndpointId id,
            CustomerId customerId,
            String url,
            String signingSecret,
            Set<WebhookEventType> eventTypes,
            boolean enabled,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        this.url = url;
        this.signingSecret = signingSecret;
        this.eventTypes = eventTypes;
        this.enabled = enabled;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    /** Register a new, enabled endpoint. */
    public static WebhookEndpoint register(
            WebhookEndpointId id,
            CustomerId customerId,
            String url,
            Set<WebhookEventType> eventTypes,
            String signingSecret,
            Instant now
    ) {
        return new WebhookEndpoint(
                id,
                customerId,
                validatedUrl(url),
                requireSecret(signingSecret),
                requireEventTypes(eventTypes),
                true,
                now,
                now
        );
    }

    /** Rehydrate from storage without re-running registration side effects. */
    public static WebhookEndpoint reconstitute(
            WebhookEndpointId id,
            CustomerId customerId,
            String url,
            String signingSecret,
            Set<WebhookEventType> eventTypes,
            boolean enabled,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new WebhookEndpoint(id, customerId, url, signingSecret, eventTypes, enabled, createdAt, updatedAt);
    }

    /** Apply a partial config change; null arguments leave that attribute unchanged. */
    public void updateConfig(String newUrl, Set<WebhookEventType> newEventTypes, Boolean newEnabled, Instant now) {
        if (newUrl != null) {
            this.url = validatedUrl(newUrl);
        }
        if (newEventTypes != null) {
            this.eventTypes = requireEventTypes(newEventTypes);
        }
        if (newEnabled != null) {
            this.enabled = newEnabled;
        }
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void rotateSecret(String newSecret, Instant now) {
        this.signingSecret = requireSecret(newSecret);
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    /** True when this endpoint is active and listening for the given event type. */
    public boolean subscribesTo(WebhookEventType type) {
        return enabled && eventTypes.contains(type);
    }

    private static String validatedUrl(String url) {
        Objects.requireNonNull(url, "url");
        String trimmed = url.strip();
        if (!trimmed.startsWith("https://")) {
            throw new IllegalArgumentException("webhook url must be an absolute https:// URL");
        }
        return trimmed;
    }

    private static Set<WebhookEventType> requireEventTypes(Set<WebhookEventType> eventTypes) {
        if (eventTypes == null || eventTypes.isEmpty()) {
            throw new IllegalArgumentException("a webhook endpoint must subscribe to at least one event type");
        }
        return EnumSet.copyOf(eventTypes);
    }

    private static String requireSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("signing secret must not be blank");
        }
        return secret;
    }

    public WebhookEndpointId id() {
        return id;
    }

    public CustomerId customerId() {
        return customerId;
    }

    public String url() {
        return url;
    }

    public String signingSecret() {
        return signingSecret;
    }

    public Set<WebhookEventType> eventTypes() {
        return EnumSet.copyOf(eventTypes);
    }

    public boolean enabled() {
        return enabled;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
