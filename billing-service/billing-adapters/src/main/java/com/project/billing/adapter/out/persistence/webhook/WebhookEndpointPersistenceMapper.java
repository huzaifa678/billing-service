package com.project.billing.adapter.out.persistence.webhook;

import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;
import com.project.billing.domain.webhook.WebhookEventType;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Maps between {@link WebhookEndpoint} and its JPA row, encoding the event-type set as CSV. */
@Component
public class WebhookEndpointPersistenceMapper {

    public WebhookEndpointJpaEntity toJpa(WebhookEndpoint endpoint) {
        return WebhookEndpointJpaEntity.builder()
                .id(endpoint.id().value())
                .customerId(endpoint.customerId().value())
                .url(endpoint.url())
                .signingSecret(endpoint.signingSecret())
                .eventTypes(encode(endpoint.eventTypes()))
                .enabled(endpoint.enabled())
                .createdAt(endpoint.createdAt())
                .updatedAt(endpoint.updatedAt())
                .build();
    }

    public WebhookEndpoint toDomain(WebhookEndpointJpaEntity entity) {
        return WebhookEndpoint.reconstitute(
                WebhookEndpointId.of(entity.getId()),
                CustomerId.of(entity.getCustomerId()),
                entity.getUrl(),
                entity.getSigningSecret(),
                decode(entity.getEventTypes()),
                entity.isEnabled(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private String encode(Set<WebhookEventType> eventTypes) {
        return eventTypes.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    private Set<WebhookEventType> decode(String csv) {
        Set<WebhookEventType> types = EnumSet.noneOf(WebhookEventType.class);
        if (csv == null || csv.isBlank()) {
            return types;
        }
        for (String name : csv.split(",")) {
            types.add(WebhookEventType.valueOf(name.strip()));
        }
        return types;
    }
}
