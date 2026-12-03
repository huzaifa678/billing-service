package com.project.billing.application.webhook.port.out;

import com.project.billing.application.webhook.payload.WebhookEventPayload;

/**
 * Outbound port for encoding a {@link WebhookEventPayload} as the JSON string stored on a delivery
 * and sent to the subscriber. Keeps the JSON library out of the application/domain layers.
 */
public interface WebhookPayloadSerializerPort {

    String toJson(WebhookEventPayload payload);
}
