package com.project.billing.adapter.in.scheduling;

import com.project.billing.application.webhook.port.in.DispatchDueWebhookDeliveriesUseCase;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Driving adapter that ticks the webhook delivery worker on a fixed delay, draining the due
 * deliveries each poll. Scheduling is already enabled app-wide (see
 * {@code adapter.out.messaging.config.EventRelayConfig}). Disabled under the {@code test} profile so
 * it does not poll (and POST to the internet) during integration tests, matching the outbox relay.
 */
@Component
@Profile("!test")
@RequiredArgsConstructor
public class WebhookDeliveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryScheduler.class);

    private final DispatchDueWebhookDeliveriesUseCase dispatchDueWebhookDeliveries;

    @Scheduled(fixedDelayString = "${billing.webhook.poll-delay-ms:5000}")
    public void dispatchDue() {
        try {
            dispatchDueWebhookDeliveries.dispatchDue();
        } catch (Exception e) {
            // Never let a poll failure kill the scheduler thread; the next tick retries.
            log.error("Webhook delivery poll failed; retrying on the next tick", e);
        }
    }
}
