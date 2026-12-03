package com.project.billing.adapter.in.rest;

import com.project.billing.adapter.in.rest.dto.InvoiceRequest;
import com.project.billing.adapter.in.rest.dto.InvoiceResponse;
import com.project.billing.adapter.in.rest.dto.PaymentRequest;
import com.project.billing.adapter.in.rest.dto.SubscriptionResponse;
import com.project.billing.application.invoice.port.in.CreateInvoiceUseCase;
import com.project.billing.application.invoice.port.in.InvoiceQueries;
import com.project.billing.application.invoice.port.in.PayInvoiceCommand;
import com.project.billing.application.invoice.port.in.PayInvoiceUseCase;
import com.project.billing.application.invoice.port.in.SubscriptionQueries;
import com.project.billing.domain.invoice.Invoice;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class BillingController {

    private final CreateInvoiceUseCase createInvoiceUseCase;
    private final PayInvoiceUseCase payInvoiceUseCase;
    private final InvoiceQueries invoiceQueries;
    private final SubscriptionQueries subscriptionQueries;
    private final InvoiceRestMapper mapper;

    @PostMapping("/invoices")
    public ResponseEntity<InvoiceResponse> createInvoice(
            @Valid @RequestBody InvoiceRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        Invoice invoice = createInvoiceUseCase.create(mapper.toCommand(request, idempotencyKey));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(invoice));
    }

    @GetMapping("/invoices/{id}")
    public ResponseEntity<InvoiceResponse> getInvoice(@PathVariable UUID id) {
        Invoice invoice = invoiceQueries.getById(id);
        return ResponseEntity.ok(mapper.toResponse(invoice));
    }

    @PostMapping("/invoices/{id}/pay")
    public ResponseEntity<String> payInvoice(
            @PathVariable UUID id,
            @Valid @RequestBody PaymentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        String status = payInvoiceUseCase.pay(new PayInvoiceCommand(id, request.methodId(), idempotencyKey));
        return ResponseEntity.ok(status);
    }

    @GetMapping("/active")
    public ResponseEntity<List<SubscriptionResponse>> getActiveSubscriptions(
            // The caller's identity comes from the gateway-verified header, not a client-supplied
            // query param, so a user can only list their own active subscriptions.
            @RequestHeader(GatewayHeaders.USER_ID) UUID userId
    ) {
        List<SubscriptionResponse> subscriptions = subscriptionQueries.activeByUser(userId)
                .stream()
                .map(mapper::toResponse)
                .toList();
        return ResponseEntity.ok(subscriptions);
    }
}
