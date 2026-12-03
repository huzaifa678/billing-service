package com.project.billing.adapter.out.persistence.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Spring Data repository for {@link WebhookDeliveryJpaEntity}. */
public interface WebhookDeliveryJpaRepository extends JpaRepository<WebhookDeliveryJpaEntity, UUID> {

    boolean existsBySourceEventIdAndEndpointId(UUID sourceEventId, UUID endpointId);
}
