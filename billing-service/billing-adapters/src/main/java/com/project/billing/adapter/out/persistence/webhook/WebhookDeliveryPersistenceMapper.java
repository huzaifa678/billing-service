package com.project.billing.adapter.out.persistence.webhook;

import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookDelivery;
import com.project.billing.domain.webhook.WebhookDeliveryId;
import com.project.billing.domain.webhook.WebhookEndpointId;
import com.project.billing.domain.webhook.WebhookEventType;
import org.springframework.stereotype.Component;

/** Maps between {@link WebhookDelivery} and its JPA row. */
@Component
public class WebhookDeliveryPersistenceMapper {

    public WebhookDeliveryJpaEntity toJpa(WebhookDelivery delivery) {
        return WebhookDeliveryJpaEntity.builder()
                .id(delivery.id().value())
                .endpointId(delivery.endpointId().value())
                .customerId(delivery.customerId().value())
                .eventType(delivery.eventType().name())
                .sourceEventId(delivery.sourceEventId())
                .payload(delivery.payload())
                .status(delivery.status())
                .attempts(delivery.attempts())
                .nextAttemptAt(delivery.nextAttemptAt())
                .lastError(delivery.lastError())
                .createdAt(delivery.createdAt())
                .updatedAt(delivery.updatedAt())
                .build();
    }

    public WebhookDelivery toDomain(WebhookDeliveryJpaEntity entity) {
        return WebhookDelivery.reconstitute(
                WebhookDeliveryId.of(entity.getId()),
                WebhookEndpointId.of(entity.getEndpointId()),
                CustomerId.of(entity.getCustomerId()),
                WebhookEventType.valueOf(entity.getEventType()),
                entity.getSourceEventId(),
                entity.getPayload(),
                entity.getStatus(),
                entity.getAttempts(),
                entity.getNextAttemptAt(),
                entity.getLastError(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
