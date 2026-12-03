package com.project.billing.adapter.out.persistence.webhook;

import com.project.billing.application.webhook.port.out.WebhookDeliveryRepositoryPort;
import com.project.billing.domain.webhook.WebhookDelivery;
import com.project.billing.domain.webhook.WebhookEndpointId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** JPA-backed {@link WebhookDeliveryRepositoryPort}. */
@Component
@RequiredArgsConstructor
public class WebhookDeliveryPersistenceAdapter implements WebhookDeliveryRepositoryPort {

    private final WebhookDeliveryJpaRepository repository;
    private final WebhookDeliveryPersistenceMapper mapper;

    @Override
    public WebhookDelivery save(WebhookDelivery delivery) {
        return mapper.toDomain(repository.save(mapper.toJpa(delivery)));
    }

    @Override
    public boolean existsBySourceEventIdAndEndpointId(UUID sourceEventId, WebhookEndpointId endpointId) {
        return repository.existsBySourceEventIdAndEndpointId(sourceEventId, endpointId.value());
    }
}
