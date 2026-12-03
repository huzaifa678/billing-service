package com.project.billing.adapter.in.rest.webhook.dto;

import com.project.billing.domain.webhook.WebhookEventType;
import jakarta.validation.constraints.Pattern;

import java.util.Set;

/**
 * Request body to update a webhook endpoint. Every field is optional. A null leaves that
 * attribute unchanged. {@code @Pattern} passes on null, so an omitted url is not rejected.
 */
public record UpdateWebhookEndpointRequest(
        @Pattern(regexp = "^https://.+", message = "url must be an absolute https:// URL") String url,
        Set<WebhookEventType> eventTypes,
        Boolean enabled
) {
}
