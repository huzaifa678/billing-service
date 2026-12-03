package com.project.billing.domain.webhook.exception;

/** Raised when a webhook endpoint is looked up by id and does not exist. Maps to HTTP 404. */
public class WebhookEndpointNotFoundException extends RuntimeException {

    public WebhookEndpointNotFoundException(String message) {
        super(message);
    }

    public static WebhookEndpointNotFoundException of(String id) {
        return new WebhookEndpointNotFoundException("webhook endpoint not found: " + id);
    }
}
