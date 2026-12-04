package com.project.billing.application.webhook.port.in;

/**
 * Inbound port driven by the scheduled delivery worker: dispatch the batch of webhook deliveries that
 * are currently due, applying retry/backoff and dead-lettering per attempt.
 */
public interface DispatchDueWebhookDeliveriesUseCase {

    void dispatchDue();
}
