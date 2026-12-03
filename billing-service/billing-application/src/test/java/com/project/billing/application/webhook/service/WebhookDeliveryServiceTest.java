package com.project.billing.application.webhook.service;

import com.project.billing.application.invoice.port.out.InvoiceReadModelPort;
import com.project.billing.application.webhook.payload.WebhookEventPayload;
import com.project.billing.application.webhook.port.in.InvoiceEventDetails;
import com.project.billing.application.webhook.port.in.InvoiceEventNotification;
import com.project.billing.application.webhook.port.out.WebhookDeliveryRepositoryPort;
import com.project.billing.application.webhook.port.out.WebhookEndpointRepositoryPort;
import com.project.billing.application.webhook.port.out.WebhookPayloadSerializerPort;
import com.project.billing.domain.invoice.Invoice;
import com.project.billing.domain.invoice.InvoiceId;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookDelivery;
import com.project.billing.domain.webhook.WebhookDeliveryStatus;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;
import com.project.billing.domain.webhook.WebhookEventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookDeliveryServiceTest {

    @Mock
    private WebhookEndpointRepositoryPort endpoints;
    @Mock
    private WebhookDeliveryRepositoryPort deliveries;
    @Mock
    private InvoiceReadModelPort invoices;
    @Mock
    private WebhookPayloadSerializerPort payloadSerializer;

    @InjectMocks
    private WebhookDeliveryService service;

    private static WebhookEndpoint endpoint(UUID customerId, Set<WebhookEventType> types) {
        return WebhookEndpoint.reconstitute(
                WebhookEndpointId.of(UUID.randomUUID()),
                CustomerId.of(customerId),
                "https://acme.example.com/hook",
                "whsec_x",
                types,
                true,
                Instant.now(),
                Instant.now()
        );
    }

    private static InvoiceEventNotification createdEvent(UUID eventId, UUID invoiceId, UUID customerId) {
        return new InvoiceEventNotification(
                eventId,
                WebhookEventType.INVOICE_CREATED,
                invoiceId,
                customerId,
                Instant.now(),
                new InvoiceEventDetails(UUID.randomUUID(), new BigDecimal("42.00"), "USD", "ISSUED",
                        Instant.now(), Instant.now())
        );
    }

    @Test
    void created_schedulesOnePendingDeliveryPerSubscribedEndpoint() {
        UUID customerId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        WebhookEndpoint a = endpoint(customerId, EnumSet.of(WebhookEventType.INVOICE_CREATED));
        WebhookEndpoint b = endpoint(customerId, EnumSet.of(WebhookEventType.INVOICE_CREATED, WebhookEventType.INVOICE_PAID));
        when(endpoints.findByCustomerId(CustomerId.of(customerId))).thenReturn(List.of(a, b));
        when(payloadSerializer.toJson(any(WebhookEventPayload.class))).thenReturn("{\"json\":true}");

        service.schedule(createdEvent(eventId, invoiceId, customerId));

        ArgumentCaptor<WebhookDelivery> saved = ArgumentCaptor.forClass(WebhookDelivery.class);
        verify(deliveries, times(2)).save(saved.capture());
        for (WebhookDelivery d : saved.getAllValues()) {
            assertEquals(WebhookDeliveryStatus.PENDING, d.status());
            assertEquals(0, d.attempts());
            assertEquals(eventId, d.sourceEventId());
            assertEquals(WebhookEventType.INVOICE_CREATED, d.eventType());
            assertEquals("{\"json\":true}", d.payload());
        }
        // customerId came from the event, so no read-model lookup was needed.
        verifyNoInteractions(invoices);
    }

    @Test
    void created_doesNotDeliverToEndpointsNotSubscribedToThatType() {
        UUID customerId = UUID.randomUUID();
        WebhookEndpoint onlyPaid = endpoint(customerId, EnumSet.of(WebhookEventType.INVOICE_PAID));
        when(endpoints.findByCustomerId(CustomerId.of(customerId))).thenReturn(List.of(onlyPaid));

        service.schedule(createdEvent(UUID.randomUUID(), UUID.randomUUID(), customerId));

        verify(deliveries, never()).save(any());
    }

    @Test
    void paid_resolvesCustomerFromInvoiceReadModelThenFansOut() {
        UUID customerId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        Invoice invoice = org.mockito.Mockito.mock(Invoice.class);
        when(invoice.customerId()).thenReturn(CustomerId.of(customerId));
        when(invoices.findById(InvoiceId.of(invoiceId))).thenReturn(Optional.of(invoice));
        WebhookEndpoint paidSub = endpoint(customerId, EnumSet.of(WebhookEventType.INVOICE_PAID));
        when(endpoints.findByCustomerId(CustomerId.of(customerId))).thenReturn(List.of(paidSub));
        when(payloadSerializer.toJson(any(WebhookEventPayload.class))).thenReturn("{}");

        service.schedule(new InvoiceEventNotification(
                UUID.randomUUID(), WebhookEventType.INVOICE_PAID, invoiceId, null, Instant.now(), null));

        verify(deliveries, times(1)).save(any());
    }

    @Test
    void lifecycleEvent_withUnknownInvoice_throwsSoItRetriesAndDeadLetters() {
        UUID invoiceId = UUID.randomUUID();
        when(invoices.findById(InvoiceId.of(invoiceId))).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> service.schedule(new InvoiceEventNotification(
                UUID.randomUUID(), WebhookEventType.INVOICE_FAILED, invoiceId, null, Instant.now(), null)));
        verify(deliveries, never()).save(any());
    }

    @Test
    void redeliveredEvent_isNotEnqueuedTwiceToTheSameEndpoint() {
        UUID customerId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        WebhookEndpoint ep = endpoint(customerId, EnumSet.of(WebhookEventType.INVOICE_CREATED));
        when(endpoints.findByCustomerId(CustomerId.of(customerId))).thenReturn(List.of(ep));
        when(payloadSerializer.toJson(any(WebhookEventPayload.class))).thenReturn("{}");
        when(deliveries.existsBySourceEventIdAndEndpointId(eventId, ep.id())).thenReturn(true);

        service.schedule(createdEvent(eventId, UUID.randomUUID(), customerId));

        verify(deliveries, never()).save(any());
    }

    @Test
    void noEndpoints_doesNothing() {
        UUID customerId = UUID.randomUUID();
        when(endpoints.findByCustomerId(CustomerId.of(customerId))).thenReturn(List.of());

        service.schedule(createdEvent(UUID.randomUUID(), UUID.randomUUID(), customerId));

        verify(deliveries, never()).save(any());
        verifyNoInteractions(payloadSerializer);
    }
}
