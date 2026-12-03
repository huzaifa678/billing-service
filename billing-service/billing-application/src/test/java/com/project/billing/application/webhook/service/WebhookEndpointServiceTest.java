package com.project.billing.application.webhook.service;

import com.project.billing.application.webhook.port.in.RegisterWebhookEndpointCommand;
import com.project.billing.application.webhook.port.in.UpdateWebhookEndpointCommand;
import com.project.billing.application.webhook.port.out.SecretGeneratorPort;
import com.project.billing.application.webhook.port.out.WebhookEndpointRepositoryPort;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;
import com.project.billing.domain.webhook.WebhookEventType;
import com.project.billing.domain.webhook.exception.WebhookEndpointNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookEndpointServiceTest {

    @Mock
    private WebhookEndpointRepositoryPort repository;
    @Mock
    private SecretGeneratorPort secretGenerator;

    @InjectMocks
    private WebhookEndpointService service;

    private static WebhookEndpoint existing(UUID id, UUID customerId) {
        return WebhookEndpoint.reconstitute(
                WebhookEndpointId.of(id),
                CustomerId.of(customerId),
                "https://old.example.com/hook",
                "whsec_old",
                EnumSet.of(WebhookEventType.INVOICE_PAID),
                true,
                Instant.now(),
                Instant.now()
        );
    }

    @Test
    void register_generatesSecretAndPersistsEnabledEndpoint() {
        UUID customerId = UUID.randomUUID();
        Set<WebhookEventType> events = EnumSet.of(WebhookEventType.INVOICE_PAID, WebhookEventType.INVOICE_FAILED);
        when(secretGenerator.generate()).thenReturn("whsec_generated");
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        WebhookEndpoint result = service.register(
                new RegisterWebhookEndpointCommand(customerId, "https://acme.example.com/hook", events));

        assertEquals(customerId, result.customerId().value());
        assertEquals("https://acme.example.com/hook", result.url());
        assertEquals("whsec_generated", result.signingSecret());
        assertEquals(events, result.eventTypes());
        assertTrue(result.enabled());
        verify(secretGenerator).generate();
        verify(repository).save(any());
    }

    @Test
    void register_rejectsNonHttpsUrl() {
        when(secretGenerator.generate()).thenReturn("whsec_generated");

        assertThrows(IllegalArgumentException.class, () -> service.register(
                new RegisterWebhookEndpointCommand(UUID.randomUUID(), "http://insecure.example.com",
                        EnumSet.of(WebhookEventType.INVOICE_PAID))));
        verify(repository, never()).save(any());
    }

    @Test
    void update_appliesPartialChangesAndKeepsSecret() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        when(repository.findById(WebhookEndpointId.of(id))).thenReturn(Optional.of(existing(id, customerId)));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        WebhookEndpoint result = service.update(new UpdateWebhookEndpointCommand(
                id, customerId, "https://new.example.com/hook", null, false));

        assertEquals("https://new.example.com/hook", result.url());
        assertFalse(result.enabled());
        assertEquals(EnumSet.of(WebhookEventType.INVOICE_PAID), result.eventTypes()); // unchanged
        assertEquals("whsec_old", result.signingSecret()); // untouched by update
    }

    @Test
    void update_unknownEndpoint_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(WebhookEndpointId.of(id))).thenReturn(Optional.empty());

        assertThrows(WebhookEndpointNotFoundException.class, () -> service.update(
                new UpdateWebhookEndpointCommand(id, UUID.randomUUID(), "https://x.example.com", null, null)));
        verify(repository, never()).save(any());
    }

    @Test
    void update_otherCustomersEndpoint_throwsNotFoundAndDoesNotSave() {
        UUID id = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        UUID attacker = UUID.randomUUID();
        when(repository.findById(WebhookEndpointId.of(id))).thenReturn(Optional.of(existing(id, owner)));

        assertThrows(WebhookEndpointNotFoundException.class, () -> service.update(
                new UpdateWebhookEndpointCommand(id, attacker, "https://x.example.com", null, null)));
        verify(repository, never()).save(any());
    }

    @Test
    void rotateSecret_replacesSecret() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        when(repository.findById(WebhookEndpointId.of(id))).thenReturn(Optional.of(existing(id, customerId)));
        when(secretGenerator.generate()).thenReturn("whsec_rotated");
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        WebhookEndpoint result = service.rotateSecret(id, customerId);

        assertEquals("whsec_rotated", result.signingSecret());
    }

    @Test
    void delete_existingEndpoint_deletesById() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        when(repository.findById(WebhookEndpointId.of(id))).thenReturn(Optional.of(existing(id, customerId)));

        service.delete(id, customerId);

        verify(repository).deleteById(WebhookEndpointId.of(id));
    }

    @Test
    void delete_otherCustomersEndpoint_throwsAndDoesNotDelete() {
        UUID id = UUID.randomUUID();
        when(repository.findById(WebhookEndpointId.of(id))).thenReturn(Optional.of(existing(id, UUID.randomUUID())));

        assertThrows(WebhookEndpointNotFoundException.class, () -> service.delete(id, UUID.randomUUID()));
        verify(repository, never()).deleteById(any());
    }

    @Test
    void getById_unknownEndpoint_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(WebhookEndpointId.of(id))).thenReturn(Optional.empty());

        assertThrows(WebhookEndpointNotFoundException.class, () -> service.getById(id, UUID.randomUUID()));
    }

    @Test
    void listByCustomer_returnsEndpointsFromRepository() {
        UUID customerId = UUID.randomUUID();
        List<WebhookEndpoint> endpoints = List.of(
                existing(UUID.randomUUID(), customerId), existing(UUID.randomUUID(), customerId));
        when(repository.findByCustomerId(CustomerId.of(customerId))).thenReturn(endpoints);

        List<WebhookEndpoint> result = service.listByCustomer(customerId);

        assertEquals(2, result.size());
        verify(repository).findByCustomerId(CustomerId.of(customerId));
    }
}
