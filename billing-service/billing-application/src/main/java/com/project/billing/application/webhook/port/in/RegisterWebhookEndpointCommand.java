package com.project.billing.application.webhook.port.in;

import com.project.billing.domain.webhook.WebhookEventType;

import java.util.Set;
import java.util.UUID;

/** Command to register a new webhook endpoint for a customer. */
public record RegisterWebhookEndpointCommand(
        UUID customerId,
        String url,
        Set<WebhookEventType> eventTypes
) {
}
