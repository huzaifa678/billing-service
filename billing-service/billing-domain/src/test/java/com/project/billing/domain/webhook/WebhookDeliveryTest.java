package com.project.billing.domain.webhook;

import com.project.billing.domain.shared.CustomerId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WebhookDeliveryTest {

    private static WebhookDelivery scheduled(Instant now) {
        return WebhookDelivery.schedule(
                WebhookDeliveryId.newId(),
                WebhookEndpointId.newId(),
                CustomerId.of(UUID.randomUUID()),
                WebhookEventType.INVOICE_PAID,
                UUID.randomUUID(),
                "{\"type\":\"invoice.paid\"}",
                now
        );
    }

    @Test
    void schedule_startsPendingDueNowWithNoAttempts() {
        Instant now = Instant.now();
        WebhookDelivery delivery = scheduled(now);

        assertEquals(WebhookDeliveryStatus.PENDING, delivery.status());
        assertEquals(0, delivery.attempts());
        assertEquals(now, delivery.nextAttemptAt());
        assertNull(delivery.lastError());
    }

    @Test
    void recordRetryableFailure_incrementsAttemptsDefersNextAttemptAndStaysPending() {
        WebhookDelivery delivery = scheduled(Instant.now());
        Instant retryAt = Instant.now().plusSeconds(60);

        delivery.recordRetryableFailure("503 from endpoint", retryAt, Instant.now());

        assertEquals(WebhookDeliveryStatus.PENDING, delivery.status());
        assertEquals(1, delivery.attempts());
        assertEquals(retryAt, delivery.nextAttemptAt());
        assertEquals("503 from endpoint", delivery.lastError());
    }

    @Test
    void markDelivered_isTerminalAndClearsError() {
        WebhookDelivery delivery = scheduled(Instant.now());
        delivery.recordRetryableFailure("timeout", Instant.now().plusSeconds(30), Instant.now());

        delivery.markDelivered(Instant.now());

        assertEquals(WebhookDeliveryStatus.DELIVERED, delivery.status());
        assertNull(delivery.lastError());
    }

    @Test
    void markDead_incrementsAttemptsAndParksAsDead() {
        WebhookDelivery delivery = scheduled(Instant.now());

        delivery.markDead("retries exhausted", Instant.now());

        assertEquals(WebhookDeliveryStatus.DEAD, delivery.status());
        assertEquals(1, delivery.attempts());
        assertEquals("retries exhausted", delivery.lastError());
    }
}
