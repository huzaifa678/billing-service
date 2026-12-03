package com.project.billing.application.webhook.port.in;

/**
 * Inbound port driven by the invoice-event ingestion consumer: fan an invoice lifecycle event out to
 * the owning customer's subscribed webhook endpoints, persisting a pending delivery per endpoint for
 * the delivery worker to send.
 */
public interface ScheduleWebhookDeliveriesUseCase {

    void schedule(InvoiceEventNotification notification);
}
