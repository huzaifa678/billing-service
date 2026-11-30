package com.project.billing.application.invoice.service;

import com.project.billing.application.invoice.port.in.CreateInvoiceCommand;
import com.project.billing.application.invoice.port.in.PayInvoiceCommand;
import com.project.billing.application.invoice.port.out.InvoiceRepositoryPort;
import com.project.billing.application.invoice.port.out.PaymentPort;
import com.project.billing.application.invoice.port.out.PaymentResult;
import com.project.billing.application.invoice.port.out.RateLimiterPort;
import com.project.billing.application.invoice.port.out.SubscriptionGatewayPort;
import com.project.billing.application.shared.port.out.IdempotencyStorePort;
import com.project.billing.application.usage.port.in.RecordUsageChargeUseCase;
import com.project.billing.domain.invoice.Invoice;
import com.project.billing.domain.invoice.InvoiceId;
import com.project.billing.domain.invoice.InvoiceStatus;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.shared.SubscriptionId;
import com.project.billing.domain.subscription.SubscriptionSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A retried create / pay carrying the same Idempotency-Key must replay, not re-run. */
@ExtendWith(MockitoExtension.class)
class InvoiceIdempotencyTest {

    @Mock
    private InvoiceRepositoryPort invoiceRepository;
    @Mock
    private PaymentPort paymentPort;
    @Mock
    private SubscriptionGatewayPort subscriptionGateway;
    @Mock
    private RateLimiterPort rateLimiter;
    @Mock
    private RecordUsageChargeUseCase recordUsageChargeUseCase;

    private FakeIdempotencyStore idempotencyStore;
    private InvoiceCommandService service;

    @BeforeEach
    void setUp() {
        idempotencyStore = new FakeIdempotencyStore();
        service = new InvoiceCommandService(
                invoiceRepository, paymentPort, subscriptionGateway,
                rateLimiter, recordUsageChargeUseCase, idempotencyStore);
    }

    @Test
    void create_sameIdempotencyKey_replaysOnRetry() {
        when(subscriptionGateway.getSubscription(any())).thenReturn(snapshot("ACTIVE"));
        when(invoiceRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CreateInvoiceCommand command = new CreateInvoiceCommand(
                UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("100.00"), "USD",
                "ISSUED", OffsetDateTime.now(), OffsetDateTime.now().plusDays(7), "key-create");

        Invoice first = service.create(command);

        when(invoiceRepository.findByIdForUpdate(any())).thenReturn(Optional.of(first));
        Invoice replay = service.create(command); // retry with the same key

        assertEquals(first.id(), replay.id());
        verify(invoiceRepository, times(1)).save(any()); // the invoice was raised once
    }

    @Test
    void pay_sameIdempotencyKey_replaysOnRetry() {
        UUID invoiceId = UUID.randomUUID();
        Invoice invoice = existingInvoice(invoiceId);
        when(invoiceRepository.findByIdForUpdate(InvoiceId.of(invoiceId))).thenReturn(Optional.of(invoice));
        when(paymentPort.pay(any(), any())).thenReturn(new PaymentResult("succeeded"));

        PayInvoiceCommand command = new PayInvoiceCommand(invoiceId, "pm_123", "key-pay");

        String first = service.pay(command);
        String replay = service.pay(command); // retry with the same key

        assertEquals("succeeded", first);
        assertEquals("succeeded", replay);
        verify(paymentPort, times(1)).pay(any(), any()); // charged once
    }

    private static SubscriptionSnapshot snapshot(String status) {
        Instant now = Instant.now();
        return new SubscriptionSnapshot(
                UUID.randomUUID().toString(), UUID.randomUUID().toString(), "plan",
                status, now, now, false, now, now);
    }

    private static Invoice existingInvoice(UUID invoiceId) {
        return Invoice.reconstitute(
                InvoiceId.of(invoiceId),
                SubscriptionId.of(UUID.randomUUID()),
                CustomerId.of(UUID.randomUUID()),
                com.project.billing.domain.shared.Money.of(new BigDecimal("100"), "USD"),
                InvoiceStatus.ISSUED,
                OffsetDateTime.now(),
                OffsetDateTime.now().plusDays(7));
    }

    /** In-memory {@link IdempotencyStorePort} so the service can be exercised without a database. */
    private static final class FakeIdempotencyStore implements IdempotencyStorePort {

        private final Map<String, Entry> entries = new HashMap<>();

        @Override
        public Optional<Entry> find(String key) {
            return Optional.ofNullable(entries.get(key));
        }

        @Override
        public boolean reserve(String key, String fingerprint, Duration ttl) {
            if (entries.containsKey(key)) {
                return false;
            }
            entries.put(key, new Entry(key, fingerprint, Status.IN_PROGRESS, null));
            return true;
        }

        @Override
        public void complete(String key, String result) {
            Entry current = entries.get(key);
            entries.put(key, new Entry(key, current.fingerprint(), Status.COMPLETED, result));
        }

        @Override
        public void release(String key) {
            entries.remove(key);
        }
    }
}
