package com.project.billing.adapter.in.messaging;

import com.project.billing.application.webhook.port.in.InvoiceEventDetails;
import com.project.billing.application.webhook.port.in.InvoiceEventNotification;
import com.project.billing.application.webhook.port.in.ScheduleWebhookDeliveriesUseCase;
import com.project.billing.domain.webhook.WebhookEventType;
import com.project.billing_service.avro.InvoiceActivated;
import com.project.billing_service.avro.InvoiceCreated;
import com.project.billing_service.avro.InvoiceFailed;
import com.project.billing_service.avro.InvoicePaid;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Consumes the {@code billing.invoice.*} lifecycle events this service publishes and fans each out to
 * the customer's subscribed webhook endpoints. Runs under its own consumer group ({@code
 * billing-webhooks}), independent of the {@code billing-service} group that drives the invoice
 * write-side, so webhook fan-out is isolated from core billing and can be scaled or replayed on its
 * own.
 *
 * <p>The {@code eventId} header (set by the outbox relay) is the fan-out idempotency key — the same
 * event redelivered at-least-once must not enqueue duplicate deliveries. {@code invoice.created}
 * carries the customer and the richer fields; the later events carry only the invoice id, so the
 * application resolves the customer from the invoice read model.
 */
@Component
@RequiredArgsConstructor
public class InvoiceWebhookEventConsumer {

    private final ScheduleWebhookDeliveriesUseCase scheduleWebhookDeliveries;

    @KafkaListener(topics = "billing.invoice.created", groupId = "billing-webhooks")
    public void onInvoiceCreated(InvoiceCreated event, @Header("eventId") String eventId) {
        scheduleWebhookDeliveries.schedule(new InvoiceEventNotification(
                UUID.fromString(eventId),
                WebhookEventType.INVOICE_CREATED,
                event.getInvoiceId(),
                event.getCustomerId(),
                event.getOccurredOn(),
                new InvoiceEventDetails(
                        event.getSubscriptionId(),
                        event.getAmount(),
                        event.getCurrency(),
                        event.getStatus(),
                        event.getIssuedAt(),
                        event.getDueAt()
                )
        ));
    }

    @KafkaListener(topics = "billing.invoice.activated", groupId = "billing-webhooks")
    public void onInvoiceActivated(InvoiceActivated event, @Header("eventId") String eventId) {
        scheduleLifecycleEvent(WebhookEventType.INVOICE_ACTIVATED, event.getInvoiceId(), event.getOccurredOn(), eventId);
    }

    @KafkaListener(topics = "billing.invoice.paid", groupId = "billing-webhooks")
    public void onInvoicePaid(InvoicePaid event, @Header("eventId") String eventId) {
        scheduleLifecycleEvent(WebhookEventType.INVOICE_PAID, event.getInvoiceId(), event.getOccurredOn(), eventId);
    }

    @KafkaListener(topics = "billing.invoice.failed", groupId = "billing-webhooks")
    public void onInvoiceFailed(InvoiceFailed event, @Header("eventId") String eventId) {
        scheduleLifecycleEvent(WebhookEventType.INVOICE_FAILED, event.getInvoiceId(), event.getOccurredOn(), eventId);
    }

    /** The post-creation events carry only the invoice id; the application resolves the customer. */
    private void scheduleLifecycleEvent(WebhookEventType type, UUID invoiceId, Instant occurredOn, String eventId) {
        scheduleWebhookDeliveries.schedule(new InvoiceEventNotification(
                UUID.fromString(eventId),
                type,
                invoiceId,
                null,
                occurredOn,
                null
        ));
    }
}
