package com.project.billing.application.webhook.port.in;

import com.project.billing.domain.webhook.WebhookEndpoint;

import java.util.List;
import java.util.UUID;

/** Inbound read port for webhook endpoints. */
public interface WebhookEndpointQueries {

    /** Loads an endpoint, enforcing that it belongs to {@code customerId} (else not found). */
    WebhookEndpoint getById(UUID endpointId, UUID customerId);

    List<WebhookEndpoint> listByCustomer(UUID customerId);
}
