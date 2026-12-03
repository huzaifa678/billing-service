package com.project.billing.adapter.out.persistence.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Spring Data repository for {@link WebhookEndpointJpaEntity}. */
public interface WebhookEndpointJpaRepository extends JpaRepository<WebhookEndpointJpaEntity, UUID> {

    List<WebhookEndpointJpaEntity> findByCustomerId(UUID customerId);
}
