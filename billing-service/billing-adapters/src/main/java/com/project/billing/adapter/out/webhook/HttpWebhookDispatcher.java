package com.project.billing.adapter.out.webhook;

import com.project.billing.application.webhook.port.out.WebhookDispatch;
import com.project.billing.application.webhook.port.out.WebhookDispatchResult;
import com.project.billing.application.webhook.port.out.WebhookDispatcherPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * JDK-{@link HttpClient} implementation of {@link WebhookDispatcherPort}. POSTs the signed payload to
 * the subscriber URL with short connect/read timeouts. Never throws: a non-2xx response or any
 * transport failure is returned as a failed {@link WebhookDispatchResult} so the dispatch service can
 * retry/back off.
 */
@Component
public class HttpWebhookDispatcher implements WebhookDispatcherPort {

    private final HttpClient httpClient;
    private final Duration readTimeout;

    public HttpWebhookDispatcher(
            @Value("${billing.webhook.http.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${billing.webhook.http.read-timeout-ms:5000}") long readTimeoutMs
    ) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                // Do not follow redirects: a webhook target must accept the POST at the registered URL.
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        this.readTimeout = Duration.ofMillis(readTimeoutMs);
    }

    @Override
    public WebhookDispatchResult dispatch(WebhookDispatch dispatch) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(dispatch.url()))
                    .timeout(readTimeout)
                    .POST(HttpRequest.BodyPublishers.ofString(dispatch.payload()));
            dispatch.headers().forEach(request::header);

            HttpResponse<Void> response = httpClient.send(request.build(), HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return WebhookDispatchResult.ok();
            }
            return WebhookDispatchResult.failed("HTTP " + status);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return WebhookDispatchResult.failed("interrupted");
        } catch (Exception e) {
            // Connection refused/reset, timeout, DNS, malformed URL — all retryable transport failures.
            return WebhookDispatchResult.failed(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
