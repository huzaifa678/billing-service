package com.project.billing.application.webhook.payload;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * The canonical body delivered to a subscriber for one invoice event, before transport encoding.
 * It is pure data: the application service builds it and an outbound
 * {@link com.project.billing.application.webhook.port.out.WebhookPayloadSerializerPort} turns it into
 * the JSON string that is stored on the delivery and later POSTed (and HMAC-signed).
 *
 * @param type       dotted event name, e.g. {@code invoice.paid}
 * @param eventId    the originating billing event id (stable across redeliveries)
 * @param occurredOn when the fact occurred
 * @param data       event-specific fields (invoice id, customer id, and for {@code invoice.created}
 *                   the amount/currency/status/dates)
 */
public record WebhookEventPayload(String type, UUID eventId, Instant occurredOn, Map<String, Object> data) {
}
