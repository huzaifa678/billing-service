package com.project.billing.adapter.out.persistence.webhook;

import com.project.billing.application.webhook.port.out.WebhookEndpointRepositoryPort;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** JPA-backed {@link WebhookEndpointRepositoryPort}. */
@Component
@RequiredArgsConstructor
public class WebhookEndpointPersistenceAdapter implements WebhookEndpointRepositoryPort {

    private final WebhookEndpointJpaRepository repository;
    private final WebhookEndpointPersistenceMapper mapper;

    @Override
    public WebhookEndpoint save(WebhookEndpoint endpoint) {
        return mapper.toDomain(repository.save(mapper.toJpa(endpoint)));
    }

    @Override
    public Optional<WebhookEndpoint> findById(WebhookEndpointId id) {
        return repository.findById(id.value()).map(mapper::toDomain);
    }

    @Override
    public List<WebhookEndpoint> findByCustomerId(CustomerId customerId) {
        return repository.findByCustomerId(customerId.value()).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public void deleteById(WebhookEndpointId id) {
        repository.deleteById(id.value());
    }
}
