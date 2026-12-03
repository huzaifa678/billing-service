package com.project.billing.adapter.out.persistence.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Persistence row for a registered webhook endpoint. {@code eventTypes} is stored as a
 * comma-separated list of {@link com.project.billing.domain.webhook.WebhookEventType} names (a
 * customer has only a handful of endpoints, each with a small subscription set, so a side table is
 * not worth it). Column names/types match the {@code webhook_endpoints} table (Liquibase changeset
 * 008) so {@code ddl-auto=validate} passes.
 */
@Entity
@Table(name = "webhook_endpoints")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WebhookEndpointJpaEntity {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "url", nullable = false, length = 2048)
    private String url;

    @Column(name = "signing_secret", nullable = false, length = 128)
    private String signingSecret;

    @Column(name = "event_types", nullable = false, length = 512)
    private String eventTypes;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
