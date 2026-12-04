package com.project.billing.application.webhook.port.out;

import java.util.Map;

/**
 * One outbound HTTP webhook POST: where to send, the exact JSON body, and the headers to send it
 * with (content type and the signature/identity headers the application computed).
 */
public record WebhookDispatch(String url, String payload, Map<String, String> headers) {
}
