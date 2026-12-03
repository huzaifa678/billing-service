package com.project.billing.application.webhook.port.in;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The richer invoice fields carried by {@code invoice.created}, used to enrich that event's webhook
 * payload. The later lifecycle events ({@code activated}/{@code paid}/{@code failed}) carry only the
 * invoice id, so they arrive with no details (null) on the {@link InvoiceEventNotification}.
 */
public record InvoiceEventDetails(
        UUID subscriptionId,
        BigDecimal amount,
        String currency,
        String status,
        Instant issuedAt,
        Instant dueAt
) {
}
