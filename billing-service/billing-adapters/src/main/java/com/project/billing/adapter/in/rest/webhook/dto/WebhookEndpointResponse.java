package com.project.billing.adapter.in.rest.webhook.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.project.billing.domain.webhook.WebhookEventType;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * REST representation of a webhook endpoint. {@code secret} is populated only on the register and
 * rotate-secret responses (it is shown once and never returned by the read endpoints); on every
 * other response it is null and {@link JsonInclude} omits it from the JSON entirely.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebhookEndpointResponse(
        UUID id,
        UUID customerId,
        String url,
        Set<WebhookEventType> eventTypes,
        boolean enabled,
        String secret,
        Instant createdAt,
        Instant updatedAt
) {
}
