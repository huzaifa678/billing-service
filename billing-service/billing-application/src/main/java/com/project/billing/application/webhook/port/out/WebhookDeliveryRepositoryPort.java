package com.project.billing.application.webhook.port.out;

import com.project.billing.domain.webhook.WebhookDelivery;
import com.project.billing.domain.webhook.WebhookEndpointId;

import java.util.UUID;

/** Outbound port for persisting webhook deliveries. */
public interface WebhookDeliveryRepositoryPort {

    WebhookDelivery save(WebhookDelivery delivery);

    /**
     * True when a delivery for this originating event has already been scheduled to this endpoint.
     * Lets the ingestion consumer skip re-enqueuing under at-least-once redelivery; the store's
     * unique {@code (source_event_id, endpoint_id)} constraint is the hard backstop against a race.
     */
    boolean existsBySourceEventIdAndEndpointId(UUID sourceEventId, WebhookEndpointId endpointId);
}
