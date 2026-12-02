package com.project.billing.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * REST request body for creating an invoice. Mirrors the previous {@code InvoiceDto}
 * wire contract; {@code invoiceId} is ignored on creation (identity is domain-assigned).
 *
 * <p>Edge (syntactic) validation lives here so malformed payloads are rejected with a 400
 * before reaching the application layer; the domain still enforces its own invariants
 * (e.g. {@code Money} currency, invoice state machine) as the authoritative guard.
 */
public record InvoiceRequest(
        UUID invoiceId,
        @NotNull UUID subscriptionId,
        @NotNull UUID customerId,
        @NotNull @Positive BigDecimal amount,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code") String currency,
        // Optional on creation defaults to DRAFT.
        @Pattern(regexp = "DRAFT|ISSUED|PAID|FAILED", message = "status must be one of DRAFT, ISSUED, PAID, FAILED") String status,
        @NotNull OffsetDateTime issuedAt,
        @NotNull OffsetDateTime dueAt
) {
}
