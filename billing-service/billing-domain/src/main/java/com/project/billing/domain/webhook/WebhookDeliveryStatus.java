package com.project.billing.domain.webhook;

/**
 * Lifecycle of a webhook delivery. A delivery is created {@link #PENDING} when an invoice event is
 * matched to a subscribed endpoint; the delivery worker then transitions it:
 * {@link #DELIVERED} on a 2xx response, back to {@link #PENDING} while retries remain, and
 * {@link #DEAD} once the retry budget is exhausted.
 */
public enum WebhookDeliveryStatus {

    /** Scheduled and awaiting (or between) delivery attempts. */
    PENDING,

    /** The endpoint acknowledged the delivery (2xx). Terminal. */
    DELIVERED,

    /** Retries exhausted without a successful acknowledgement. Terminal; parked for inspection. */
    DEAD
}
