package com.project.billing.application.webhook.service;

import com.project.billing.application.invoice.port.out.InvoiceReadModelPort;
import com.project.billing.application.webhook.payload.WebhookEventPayload;
import com.project.billing.application.webhook.port.in.InvoiceEventDetails;
import com.project.billing.application.webhook.port.in.InvoiceEventNotification;
import com.project.billing.application.webhook.port.in.ScheduleWebhookDeliveriesUseCase;
import com.project.billing.application.webhook.port.out.WebhookDeliveryRepositoryPort;
import com.project.billing.application.webhook.port.out.WebhookEndpointRepositoryPort;
import com.project.billing.application.webhook.port.out.WebhookPayloadSerializerPort;
import com.project.billing.domain.invoice.InvoiceId;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookDelivery;
import com.project.billing.domain.webhook.WebhookDeliveryId;
import com.project.billing.domain.webhook.WebhookEndpoint;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Fans an invoice lifecycle event out to the owning customer's subscribed webhook endpoints,
 * persisting one pending {@link WebhookDelivery} per endpoint for the delivery worker.
 *
 * <p>The customer is taken from the event when it carries one ({@code invoice.created}) and otherwise
 * resolved from the invoice read model. Fan-out is idempotent per (event, endpoint) so at-least-once
 * redelivery of a billing event does not enqueue duplicate POSTs. The payload is built once per event
 * and shared across that event's deliveries.
 */
@Service
@RequiredArgsConstructor
public class WebhookDeliveryService implements ScheduleWebhookDeliveriesUseCase {

    private final WebhookEndpointRepositoryPort endpoints;
    private final WebhookDeliveryRepositoryPort deliveries;
    private final InvoiceReadModelPort invoices;
    private final WebhookPayloadSerializerPort payloadSerializer;

    @Override
    @Transactional
    public void schedule(InvoiceEventNotification notification) {
        UUID customerId = notification.customerId() != null
                ? notification.customerId()
                : resolveCustomer(notification.invoiceId());

        List<WebhookEndpoint> subscribed = endpoints.findByCustomerId(CustomerId.of(customerId)).stream()
                .filter(endpoint -> endpoint.subscribesTo(notification.eventType()))
                .toList();
        if (subscribed.isEmpty()) {
            return;
        }

        String payload = payloadSerializer.toJson(buildPayload(notification, customerId));
        Instant now = Instant.now();
        for (WebhookEndpoint endpoint : subscribed) {
            if (deliveries.existsBySourceEventIdAndEndpointId(notification.sourceEventId(), endpoint.id())) {
                continue; // already fanned out to this endpoint for this event
            }
            deliveries.save(WebhookDelivery.schedule(
                    WebhookDeliveryId.newId(),
                    endpoint.id(),
                    CustomerId.of(customerId),
                    notification.eventType(),
                    notification.sourceEventId(),
                    payload,
                    now
            ));
        }
    }

    private UUID resolveCustomer(UUID invoiceId) {
        return invoices.findById(InvoiceId.of(invoiceId))
                .map(invoice -> invoice.customerId().value())
                .orElseThrow(() -> new IllegalStateException(
                        "no invoice projection for " + invoiceId + "; cannot resolve customer for webhook fan-out"));
    }

    private WebhookEventPayload buildPayload(InvoiceEventNotification notification, UUID customerId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("invoiceId", notification.invoiceId().toString());
        data.put("customerId", customerId.toString());

        InvoiceEventDetails details = notification.details();
        if (details != null) {
            data.put("subscriptionId", details.subscriptionId() == null ? null : details.subscriptionId().toString());
            data.put("amount", details.amount());
            data.put("currency", details.currency());
            data.put("status", details.status());
            data.put("issuedAt", details.issuedAt() == null ? null : details.issuedAt().toString());
            data.put("dueAt", details.dueAt() == null ? null : details.dueAt().toString());
        }

        return new WebhookEventPayload(
                notification.eventType().eventName(),
                notification.sourceEventId(),
                notification.occurredOn(),
                data
        );
    }
}
