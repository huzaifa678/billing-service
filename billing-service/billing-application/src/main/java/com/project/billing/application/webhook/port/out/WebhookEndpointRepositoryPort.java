package com.project.billing.application.webhook.port.out;

import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;

import java.util.List;
import java.util.Optional;

/** Outbound port for persisting and loading webhook endpoints. */
public interface WebhookEndpointRepositoryPort {

    WebhookEndpoint save(WebhookEndpoint endpoint);

    Optional<WebhookEndpoint> findById(WebhookEndpointId id);

    List<WebhookEndpoint> findByCustomerId(CustomerId customerId);

    void deleteById(WebhookEndpointId id);
}
