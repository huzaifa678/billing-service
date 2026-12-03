package com.project.billing.adapter.out.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.billing.application.webhook.payload.WebhookEventPayload;
import com.project.billing.application.webhook.port.out.WebhookPayloadSerializerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Jackson implementation of {@link WebhookPayloadSerializerPort}. Encodes the payload as a stable,
 * flat JSON envelope. {@code type}, {@code eventId}, {@code occurredOn}, and a nested {@code data}
 * object using the application's configured {@link ObjectMapper} (ISO-8601 timestamps).
 */
@Component
@RequiredArgsConstructor
public class JacksonWebhookPayloadSerializer implements WebhookPayloadSerializerPort {

    private final ObjectMapper objectMapper;

    @Override
    public String toJson(WebhookEventPayload payload) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", payload.type());
        envelope.put("eventId", payload.eventId().toString());
        envelope.put("occurredOn", payload.occurredOn());
        envelope.put("data", payload.data());
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("failed to serialize webhook payload for event " + payload.eventId(), e);
        }
    }
}
