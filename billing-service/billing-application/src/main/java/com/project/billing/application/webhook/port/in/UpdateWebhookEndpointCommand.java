package com.project.billing.application.webhook.port.in;

import com.project.billing.domain.webhook.WebhookEventType;

import java.util.Set;
import java.util.UUID;

/**
 * Command to change a webhook endpoint's configuration. {@code customerId} is the authenticated
 * caller, used to enforce ownership. {@code url}, {@code eventTypes} and {@code enabled} are each
 * optional (null = leave unchanged) so callers can PATCH a single field.
 */
public record UpdateWebhookEndpointCommand(
        UUID endpointId,
        UUID customerId,
        String url,
        Set<WebhookEventType> eventTypes,
        Boolean enabled
) {
}
