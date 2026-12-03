package com.project.billing.application.webhook.port.in;

import com.project.billing.domain.webhook.WebhookEventType;

import java.time.Instant;
import java.util.UUID;

/**
 * An invoice lifecycle event observed from the billing event stream, to be fanned out to the
 * customer's subscribed webhook endpoints.
 *
 * @param sourceEventId the originating billing event id — the idempotency key for fan-out under
 *                      at-least-once consumption
 * @param eventType     which lifecycle event this is
 * @param invoiceId     the invoice the event is about
 * @param customerId    the owning customer, when the event carries it ({@code invoice.created}); null
 *                      for the later events, where the service resolves it from {@code invoiceId}
 * @param occurredOn    when the fact occurred
 * @param details       extra invoice fields for the payload; present only for {@code invoice.created}
 */
public record InvoiceEventNotification(
        UUID sourceEventId,
        WebhookEventType eventType,
        UUID invoiceId,
        UUID customerId,
        Instant occurredOn,
        InvoiceEventDetails details
) {
}
