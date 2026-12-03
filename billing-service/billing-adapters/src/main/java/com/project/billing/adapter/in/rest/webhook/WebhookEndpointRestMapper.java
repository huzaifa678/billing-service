package com.project.billing.adapter.in.rest.webhook;

import com.project.billing.adapter.in.rest.webhook.dto.WebhookEndpointResponse;
import com.project.billing.domain.webhook.WebhookEndpoint;
import org.springframework.stereotype.Component;

/** Maps the {@link WebhookEndpoint} aggregate to its REST response. */
@Component
public class WebhookEndpointRestMapper {

    /** Read/update view: never exposes the signing secret. */
    public WebhookEndpointResponse toResponse(WebhookEndpoint endpoint) {
        return toResponse(endpoint, false);
    }

    /** Register/rotate view: {@code includeSecret} surfaces the secret exactly once. */
    public WebhookEndpointResponse toResponse(WebhookEndpoint endpoint, boolean includeSecret) {
        return new WebhookEndpointResponse(
                endpoint.id().value(),
                endpoint.customerId().value(),
                endpoint.url(),
                endpoint.eventTypes(),
                endpoint.enabled(),
                includeSecret ? endpoint.signingSecret() : null,
                endpoint.createdAt(),
                endpoint.updatedAt()
        );
    }
}
