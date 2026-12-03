package com.project.billing.adapter.in.rest.webhook;

import com.project.billing.adapter.in.rest.GatewayHeaders;
import com.project.billing.adapter.in.rest.webhook.dto.RegisterWebhookEndpointRequest;
import com.project.billing.adapter.in.rest.webhook.dto.UpdateWebhookEndpointRequest;
import com.project.billing.adapter.in.rest.webhook.dto.WebhookEndpointResponse;
import com.project.billing.application.webhook.port.in.RegisterWebhookEndpointCommand;
import com.project.billing.application.webhook.port.in.UpdateWebhookEndpointCommand;
import com.project.billing.application.webhook.port.in.WebhookEndpointManagementUseCase;
import com.project.billing.application.webhook.port.in.WebhookEndpointQueries;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Management API for the per-customer webhook endpoint registry under
 * {@code /api/v1/billing/webhooks}. The owning customer is always the authenticated caller from the
 * gateway's {@code X-User-Id} header — never a client-supplied id — so every operation is scoped to
 * (and ownership-checked against) that customer. The signing secret is returned only by register and
 * rotate-secret; the read/update responses omit it.
 */
@RestController
@RequestMapping("/api/v1/billing/webhooks")
@RequiredArgsConstructor
public class WebhookEndpointController {

    private final WebhookEndpointManagementUseCase management;
    private final WebhookEndpointQueries queries;
    private final WebhookEndpointRestMapper mapper;

    @PostMapping
    public ResponseEntity<WebhookEndpointResponse> register(
            @RequestHeader(GatewayHeaders.USER_ID) UUID customerId,
            @Valid @RequestBody RegisterWebhookEndpointRequest request
    ) {
        var endpoint = management.register(new RegisterWebhookEndpointCommand(
                customerId, request.url(), request.eventTypes()));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(endpoint, true));
    }

    @GetMapping
    public List<WebhookEndpointResponse> list(@RequestHeader(GatewayHeaders.USER_ID) UUID customerId) {
        return queries.listByCustomer(customerId).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public WebhookEndpointResponse get(
            @RequestHeader(GatewayHeaders.USER_ID) UUID customerId,
            @PathVariable UUID id
    ) {
        return mapper.toResponse(queries.getById(id, customerId));
    }

    @PutMapping("/{id}")
    public WebhookEndpointResponse update(
            @RequestHeader(GatewayHeaders.USER_ID) UUID customerId,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateWebhookEndpointRequest request
    ) {
        var endpoint = management.update(new UpdateWebhookEndpointCommand(
                id, customerId, request.url(), request.eventTypes(), request.enabled()));
        return mapper.toResponse(endpoint);
    }

    @PostMapping("/{id}/rotate-secret")
    public WebhookEndpointResponse rotateSecret(
            @RequestHeader(GatewayHeaders.USER_ID) UUID customerId,
            @PathVariable UUID id
    ) {
        return mapper.toResponse(management.rotateSecret(id, customerId), true);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @RequestHeader(GatewayHeaders.USER_ID) UUID customerId,
            @PathVariable UUID id
    ) {
        management.delete(id, customerId);
        return ResponseEntity.noContent().build();
    }
}
