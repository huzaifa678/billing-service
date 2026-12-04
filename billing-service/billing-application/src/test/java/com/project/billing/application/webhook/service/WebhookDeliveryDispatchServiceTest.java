package com.project.billing.application.webhook.service;

import com.project.billing.application.webhook.port.out.WebhookDispatch;
import com.project.billing.application.webhook.port.out.WebhookDispatchResult;
import com.project.billing.application.webhook.port.out.WebhookDispatcherPort;
import com.project.billing.application.webhook.port.out.WebhookDeliveryRepositoryPort;
import com.project.billing.application.webhook.port.out.WebhookEndpointRepositoryPort;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookDelivery;
import com.project.billing.domain.webhook.WebhookDeliveryId;
import com.project.billing.domain.webhook.WebhookDeliveryStatus;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;
import com.project.billing.domain.webhook.WebhookEventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookDeliveryDispatchServiceTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final long BACKOFF_BASE = 30;
    private static final long MAX_BACKOFF = 3600;

    @Mock
    private WebhookDeliveryRepositoryPort deliveries;
    @Mock
    private WebhookEndpointRepositoryPort endpoints;
    @Mock
    private WebhookDispatcherPort dispatcher;
    @Mock
    private WebhookSigner signer;

    private WebhookDeliveryDispatchService service() {
        return new WebhookDeliveryDispatchService(
                deliveries, endpoints, dispatcher, signer, MAX_ATTEMPTS, BACKOFF_BASE, MAX_BACKOFF, 50);
    }

    private static WebhookEndpoint endpoint(UUID endpointId, boolean enabled) {
        return WebhookEndpoint.reconstitute(
                WebhookEndpointId.of(endpointId),
                CustomerId.of(UUID.randomUUID()),
                "https://acme.example.com/hook",
                "whsec_secret",
                EnumSet.of(WebhookEventType.INVOICE_PAID),
                enabled,
                Instant.now(),
                Instant.now());
    }

    private static WebhookDelivery delivery(UUID endpointId, int attempts) {
        Instant now = Instant.now();
        return WebhookDelivery.reconstitute(
                WebhookDeliveryId.newId(),
                WebhookEndpointId.of(endpointId),
                CustomerId.of(UUID.randomUUID()),
                WebhookEventType.INVOICE_PAID,
                UUID.randomUUID(),
                "{\"type\":\"invoice.paid\"}",
                WebhookDeliveryStatus.PENDING,
                attempts,
                now.minusSeconds(1),
                null,
                now,
                now);
    }

    @Test
    void successfulDispatch_marksDeliveredAndSignsWithEndpointSecret() {
        UUID endpointId = UUID.randomUUID();
        WebhookDelivery d = delivery(endpointId, 0);
        when(deliveries.findDueForDispatch(any(), eq(50))).thenReturn(List.of(d));
        when(endpoints.findById(WebhookEndpointId.of(endpointId))).thenReturn(Optional.of(endpoint(endpointId, true)));
        when(signer.sign(eq("whsec_secret"), anyLong(), anyString())).thenReturn("deadbeef");
        when(dispatcher.dispatch(any())).thenReturn(WebhookDispatchResult.ok());

        service().dispatchDue();

        assertEquals(WebhookDeliveryStatus.DELIVERED, d.status());
        ArgumentCaptor<WebhookDispatch> sent = ArgumentCaptor.forClass(WebhookDispatch.class);
        verify(dispatcher).dispatch(sent.capture());
        assertEquals("https://acme.example.com/hook", sent.getValue().url());
        assertTrue(sent.getValue().headers().get("X-Webhook-Signature").endsWith(",v1=deadbeef"));
        assertEquals("invoice.paid", sent.getValue().headers().get("X-Webhook-Event"));
        verify(deliveries).save(d);
    }

    @Test
    void failureWithRetriesLeft_staysPendingAndBacksOff() {
        UUID endpointId = UUID.randomUUID();
        WebhookDelivery d = delivery(endpointId, 0);
        Instant before = Instant.now();
        when(deliveries.findDueForDispatch(any(), eq(50))).thenReturn(List.of(d));
        when(endpoints.findById(WebhookEndpointId.of(endpointId))).thenReturn(Optional.of(endpoint(endpointId, true)));
        when(signer.sign(anyString(), anyLong(), anyString())).thenReturn("sig");
        when(dispatcher.dispatch(any())).thenReturn(WebhookDispatchResult.failed("HTTP 503"));

        service().dispatchDue();

        assertEquals(WebhookDeliveryStatus.PENDING, d.status());
        assertEquals(1, d.attempts());
        assertEquals("HTTP 503", d.lastError());
        assertTrue(d.nextAttemptAt().isAfter(before.plusSeconds(BACKOFF_BASE - 1)));
        verify(deliveries).save(d);
    }

    @Test
    void failureOnLastAttempt_isDeadLettered() {
        UUID endpointId = UUID.randomUUID();
        WebhookDelivery d = delivery(endpointId, MAX_ATTEMPTS - 1); // next failure exhausts the budget
        when(deliveries.findDueForDispatch(any(), eq(50))).thenReturn(List.of(d));
        when(endpoints.findById(WebhookEndpointId.of(endpointId))).thenReturn(Optional.of(endpoint(endpointId, true)));
        when(signer.sign(anyString(), anyLong(), anyString())).thenReturn("sig");
        when(dispatcher.dispatch(any())).thenReturn(WebhookDispatchResult.failed("HTTP 500"));

        service().dispatchDue();

        assertEquals(WebhookDeliveryStatus.DEAD, d.status());
        assertEquals(MAX_ATTEMPTS, d.attempts());
        verify(deliveries).save(d);
    }

    @Test
    void endpointGone_isDeadLetteredWithoutDispatch() {
        UUID endpointId = UUID.randomUUID();
        WebhookDelivery d = delivery(endpointId, 0);
        when(deliveries.findDueForDispatch(any(), eq(50))).thenReturn(List.of(d));
        when(endpoints.findById(WebhookEndpointId.of(endpointId))).thenReturn(Optional.empty());

        service().dispatchDue();

        assertEquals(WebhookDeliveryStatus.DEAD, d.status());
        verify(dispatcher, never()).dispatch(any());
        verify(deliveries).save(d);
    }

    @Test
    void disabledEndpoint_isDeadLetteredWithoutDispatch() {
        UUID endpointId = UUID.randomUUID();
        WebhookDelivery d = delivery(endpointId, 0);
        when(deliveries.findDueForDispatch(any(), eq(50))).thenReturn(List.of(d));
        when(endpoints.findById(WebhookEndpointId.of(endpointId))).thenReturn(Optional.of(endpoint(endpointId, false)));

        service().dispatchDue();

        assertEquals(WebhookDeliveryStatus.DEAD, d.status());
        verify(dispatcher, never()).dispatch(any());
        verify(deliveries).save(d);
    }
}
