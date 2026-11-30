package com.project.billing.application.invoice.port.in;

import java.util.UUID;

/**
 * Command to pay an invoice with a given payment method.
 *
 * <p>{@code idempotencyKey} is optional (the forwarded {@code Idempotency-Key} header): a retry
 * carrying the same key replays the recorded result instead of attempting a second charge.
 */
public record PayInvoiceCommand(UUID invoiceId, String paymentMethodId, String idempotencyKey) {
}
