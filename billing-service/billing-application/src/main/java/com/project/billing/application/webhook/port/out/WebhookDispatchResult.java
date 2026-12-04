package com.project.billing.application.webhook.port.out;

/**
 * Outcome of one webhook POST attempt. {@code success} is true only on a 2xx response; otherwise
 * {@code detail} carries a short reason (e.g. {@code "HTTP 500"} or {@code "I/O error: ..."}) for the
 * delivery's {@code lastError}.
 */
public record WebhookDispatchResult(boolean success, String detail) {

    public static WebhookDispatchResult ok() {
        return new WebhookDispatchResult(true, null);
    }

    public static WebhookDispatchResult failed(String detail) {
        return new WebhookDispatchResult(false, detail);
    }
}
