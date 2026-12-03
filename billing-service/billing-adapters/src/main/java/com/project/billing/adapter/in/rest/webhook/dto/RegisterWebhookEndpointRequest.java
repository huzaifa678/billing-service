package com.project.billing.adapter.in.rest.webhook.dto;

import com.project.billing.domain.webhook.WebhookEventType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.Set;

/**
 * Request body to register a webhook endpoint. The owning customer is taken from the gateway's
 * authenticated {@code X-User-Id} header, not the body, so a caller can only register endpoints
 * for themselves.
 */
public record RegisterWebhookEndpointRequest(
        @NotNull @Pattern(regexp = "^https://.+", message = "url must be an absolute https:// URL") String url,
        @NotEmpty Set<WebhookEventType> eventTypes
) {
}
