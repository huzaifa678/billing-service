package com.project.billing.application.webhook.port.out;

/**
 * Outbound port for the HTTP transport that POSTs a signed webhook to a subscriber endpoint. The
 * implementation applies the connect/read timeouts and must not throw on a non-2xx response or an
 * I/O failure — it reports them as a failed {@link WebhookDispatchResult} so the dispatch service
 * can apply retry/backoff.
 */
public interface WebhookDispatcherPort {

    WebhookDispatchResult dispatch(WebhookDispatch dispatch);
}
