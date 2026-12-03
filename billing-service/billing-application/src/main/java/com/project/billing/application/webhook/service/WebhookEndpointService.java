package com.project.billing.application.webhook.service;

import com.project.billing.application.webhook.port.in.RegisterWebhookEndpointCommand;
import com.project.billing.application.webhook.port.in.UpdateWebhookEndpointCommand;
import com.project.billing.application.webhook.port.in.WebhookEndpointManagementUseCase;
import com.project.billing.application.webhook.port.in.WebhookEndpointQueries;
import com.project.billing.application.webhook.port.out.SecretGeneratorPort;
import com.project.billing.application.webhook.port.out.WebhookEndpointRepositoryPort;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;
import com.project.billing.domain.webhook.exception.WebhookEndpointNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Application service for the webhook endpoint registry. Generates the signing secret on
 * registration/rotation (via {@link SecretGeneratorPort}) and enforces the aggregate's invariants
 * through {@link WebhookEndpoint}. Writes run in a transaction; reads are read-only.
 */
@Service
@RequiredArgsConstructor
public class WebhookEndpointService implements WebhookEndpointManagementUseCase, WebhookEndpointQueries {

    private final WebhookEndpointRepositoryPort repository;
    private final SecretGeneratorPort secretGenerator;

    @Override
    @Transactional
    public WebhookEndpoint register(RegisterWebhookEndpointCommand command) {
        WebhookEndpoint endpoint = WebhookEndpoint.register(
                WebhookEndpointId.newId(),
                CustomerId.of(command.customerId()),
                command.url(),
                command.eventTypes(),
                secretGenerator.generate(),
                Instant.now()
        );
        return repository.save(endpoint);
    }

    @Override
    @Transactional
    public WebhookEndpoint update(UpdateWebhookEndpointCommand command) {
        WebhookEndpoint endpoint = load(command.endpointId(), command.customerId());
        endpoint.updateConfig(command.url(), command.eventTypes(), command.enabled(), Instant.now());
        return repository.save(endpoint);
    }

    @Override
    @Transactional
    public WebhookEndpoint rotateSecret(UUID endpointId, UUID customerId) {
        WebhookEndpoint endpoint = load(endpointId, customerId);
        endpoint.rotateSecret(secretGenerator.generate(), Instant.now());
        return repository.save(endpoint);
    }

    @Override
    @Transactional
    public void delete(UUID endpointId, UUID customerId) {
        // Fail with 404 rather than silently no-op when the id is unknown or not the caller's.
        load(endpointId, customerId);
        repository.deleteById(WebhookEndpointId.of(endpointId));
    }

    @Override
    @Transactional(readOnly = true)
    public WebhookEndpoint getById(UUID endpointId, UUID customerId) {
        return load(endpointId, customerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WebhookEndpoint> listByCustomer(UUID customerId) {
        return repository.findByCustomerId(CustomerId.of(customerId));
    }

    /**
     * Loads an endpoint and enforces ownership: an endpoint that belongs to another customer is
     * reported as not found (404) rather than forbidden (403), so the API does not reveal that an
     * id exists to anyone but its owner.
     */
    private WebhookEndpoint load(UUID endpointId, UUID customerId) {
        WebhookEndpointId id = WebhookEndpointId.of(endpointId);
        return repository.findById(id)
                .filter(endpoint -> endpoint.customerId().value().equals(customerId))
                .orElseThrow(() -> WebhookEndpointNotFoundException.of(id.toString()));
    }
}
