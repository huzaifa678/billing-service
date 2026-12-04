package com.project.billing.adapter.out.persistence.webhook;

import com.project.billing.domain.webhook.WebhookDeliveryStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.QueryHint;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Spring Data repository for {@link WebhookDeliveryJpaEntity}. */
public interface WebhookDeliveryJpaRepository extends JpaRepository<WebhookDeliveryJpaEntity, UUID> {

    boolean existsBySourceEventIdAndEndpointId(UUID sourceEventId, UUID endpointId);

    /**
     * Due deliveries ({@code status} and {@code nextAttemptAt <= now}), oldest-due first, locked
     * {@code FOR UPDATE SKIP LOCKED}. The {@code jakarta.persistence.lock.timeout = -2} hint is
     * Hibernate's encoding of {@code SKIP LOCKED}, so concurrent workers each claim a disjoint batch
     * and never dispatch the same delivery twice. Backed by {@code webhook_deliveries_due_idx}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select d from WebhookDeliveryJpaEntity d "
            + "where d.status = :status and d.nextAttemptAt <= :now order by d.nextAttemptAt asc")
    List<WebhookDeliveryJpaEntity> findDueForDispatch(
            @Param("status") WebhookDeliveryStatus status, @Param("now") Instant now, Pageable pageable);
}
