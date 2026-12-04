package com.project.billing.application.webhook.service;

import com.project.billing.application.webhook.port.in.DispatchDueWebhookDeliveriesUseCase;
import com.project.billing.application.webhook.port.out.WebhookDeliveryRepositoryPort;
import com.project.billing.application.webhook.port.out.WebhookDispatch;
import com.project.billing.application.webhook.port.out.WebhookDispatchResult;
import com.project.billing.application.webhook.port.out.WebhookDispatcherPort;
import com.project.billing.application.webhook.port.out.WebhookEndpointRepositoryPort;
import com.project.billing.domain.webhook.WebhookDelivery;
import com.project.billing.domain.webhook.WebhookEndpoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Drains the due webhook deliveries: for each, signs the stored payload with the endpoint's secret,
 * POSTs it, and transitions the delivery — {@code DELIVERED} on success, back to {@code PENDING} with
 * exponential backoff while retries remain, and {@code DEAD} once the attempt budget is spent. A
 * delivery whose endpoint has since been removed or disabled is dead-lettered without a POST.
 *
 * <p>Runs in one transaction: {@code findDueForDispatch} claims the batch under {@code FOR UPDATE SKIP
 * LOCKED}, so the rows stay locked (and invisible to other instances) until the dispatch results are
 * saved and the transaction commits. The HTTP call happens inside that transaction — as the outbox
 * relay also does with its Kafka send — so the connect/read timeouts are kept short and the batch
 * small to bound how long the locks are held.
 */
@Service
public class WebhookDeliveryDispatchService implements DispatchDueWebhookDeliveriesUseCase {

    private final WebhookDeliveryRepositoryPort deliveries;
    private final WebhookEndpointRepositoryPort endpoints;
    private final WebhookDispatcherPort dispatcher;
    private final WebhookSigner signer;
    private final int maxAttempts;
    private final long backoffBaseSeconds;
    private final long maxBackoffSeconds;
    private final int batchSize;

    public WebhookDeliveryDispatchService(
            WebhookDeliveryRepositoryPort deliveries,
            WebhookEndpointRepositoryPort endpoints,
            WebhookDispatcherPort dispatcher,
            WebhookSigner signer,
            @Value("${billing.webhook.max-attempts:6}") int maxAttempts,
            @Value("${billing.webhook.backoff-base-seconds:30}") long backoffBaseSeconds,
            @Value("${billing.webhook.max-backoff-seconds:3600}") long maxBackoffSeconds,
            @Value("${billing.webhook.batch-size:50}") int batchSize
    ) {
        this.deliveries = deliveries;
        this.endpoints = endpoints;
        this.dispatcher = dispatcher;
        this.signer = signer;
        this.maxAttempts = maxAttempts;
        this.backoffBaseSeconds = backoffBaseSeconds;
        this.maxBackoffSeconds = maxBackoffSeconds;
        this.batchSize = batchSize;
    }

    @Override
    @Transactional
    public void dispatchDue() {
        Instant now = Instant.now();
        for (WebhookDelivery delivery : deliveries.findDueForDispatch(now, batchSize)) {
            process(delivery, now);
        }
    }

    private void process(WebhookDelivery delivery, Instant now) {
        Optional<WebhookEndpoint> endpoint = endpoints.findById(delivery.endpointId());
        if (endpoint.isEmpty() || !endpoint.get().enabled()) {
            // Nothing to deliver to and nothing a retry would fix — park it.
            delivery.markDead("endpoint is disabled or no longer exists", now);
            deliveries.save(delivery);
            return;
        }

        WebhookDispatchResult result = dispatcher.dispatch(sign(endpoint.get(), delivery, now));
        if (result.success()) {
            delivery.markDelivered(now);
        } else if (delivery.attempts() + 1 >= maxAttempts) {
            delivery.markDead(result.detail(), now);
        } else {
            delivery.recordRetryableFailure(result.detail(), nextAttemptAt(now, delivery.attempts()), now);
        }
        deliveries.save(delivery);
    }

    private WebhookDispatch sign(WebhookEndpoint endpoint, WebhookDelivery delivery, Instant now) {
        long timestamp = now.getEpochSecond();
        String signature = signer.sign(endpoint.signingSecret(), timestamp, delivery.payload());
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("X-Webhook-Id", delivery.id().toString());
        headers.put("X-Webhook-Event", delivery.eventType().eventName());
        headers.put("X-Webhook-Signature", "t=" + timestamp + ",v1=" + signature);
        return new WebhookDispatch(endpoint.url(), delivery.payload(), headers);
    }

    /** Exponential backoff from the current attempt count, capped: base * 2^attempts. */
    private Instant nextAttemptAt(Instant now, int priorAttempts) {
        int exponent = Math.min(priorAttempts, 16); // guard the shift against overflow
        long delay = backoffBaseSeconds * (1L << exponent);
        if (delay <= 0 || delay > maxBackoffSeconds) {
            delay = maxBackoffSeconds;
        }
        return now.plusSeconds(delay);
    }
}
