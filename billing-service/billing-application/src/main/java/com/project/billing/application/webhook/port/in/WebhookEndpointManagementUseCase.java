package com.project.billing.application.webhook.port.in;

import com.project.billing.domain.webhook.WebhookEndpoint;

import java.util.UUID;

/**
 * Inbound port for managing webhook endpoints (the customer-facing registry CRUD). {@code register}
 * and {@code rotateSecret} return the endpoint with its freshly generated secret so the caller can
 * surface it once — it is not readable again afterwards.
 */
public interface WebhookEndpointManagementUseCase {

    WebhookEndpoint register(RegisterWebhookEndpointCommand command);

    WebhookEndpoint update(UpdateWebhookEndpointCommand command);

    WebhookEndpoint rotateSecret(UUID endpointId, UUID customerId);

    void delete(UUID endpointId, UUID customerId);
}
