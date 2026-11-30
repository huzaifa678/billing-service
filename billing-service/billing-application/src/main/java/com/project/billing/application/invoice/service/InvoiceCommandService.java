package com.project.billing.application.invoice.service;

import com.project.billing.application.exception.IdempotencyConflictException;
import com.project.billing.application.invoice.port.in.CreateInitialInvoiceCommand;
import com.project.billing.application.invoice.port.in.CreateInitialInvoiceUseCase;
import com.project.billing.application.invoice.port.in.CreateInvoiceCommand;
import com.project.billing.application.invoice.port.in.CreateInvoiceUseCase;
import com.project.billing.application.invoice.port.in.HandleSubscriptionUpdateUseCase;
import com.project.billing.application.invoice.port.in.PayInvoiceCommand;
import com.project.billing.application.invoice.port.in.PayInvoiceUseCase;
import com.project.billing.application.invoice.port.in.SubscriptionUpdateCommand;
import com.project.billing.application.invoice.port.out.InvoiceRepositoryPort;
import com.project.billing.application.invoice.port.out.PaymentPort;
import com.project.billing.application.invoice.port.out.PaymentResult;
import com.project.billing.application.invoice.port.out.RateLimiterPort;
import com.project.billing.application.invoice.port.out.SubscriptionGatewayPort;
import com.project.billing.application.shared.port.out.IdempotencyStorePort;
import com.project.billing.application.usage.port.in.RecordUsageChargeCommand;
import com.project.billing.application.usage.port.in.RecordUsageChargeUseCase;
import com.project.billing.domain.exception.InvalidSubscriptionStateException;
import com.project.billing.domain.exception.InvoiceNotFoundException;
import com.project.billing.domain.exception.PaymentFailedException;
import com.project.billing.domain.invoice.Invoice;
import com.project.billing.domain.invoice.InvoiceId;
import com.project.billing.domain.invoice.InvoiceStatus;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.shared.Money;
import com.project.billing.domain.shared.SubscriptionId;
import com.project.billing.domain.subscription.SubscriptionSnapshot;
import com.project.billing.domain.usage.Metric;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Command side for invoices. Orchestrates the aggregate lifecycle (create, pay,
 * initial issue, subscription-driven activation/failure) and delegates payment,
 * subscription lookups, rate limiting and usage recording to outbound ports.
 *
 * <p>The two gateway-facing mutations (create, pay) are idempotent: when the request carries an
 * {@code Idempotency-Key}, a retry replays the recorded result instead of raising a second invoice
 * or attempting a second charge. The key is reserved before the work and completed with the work in
 * this transaction (see {@link #idempotent}).
 */
@Service
@RequiredArgsConstructor
public class InvoiceCommandService implements
        CreateInvoiceUseCase,
        PayInvoiceUseCase,
        CreateInitialInvoiceUseCase,
        HandleSubscriptionUpdateUseCase {

    /** A reservation older than this is treated as abandoned (crashed run) and may be reclaimed. */
    private static final Duration IDEMPOTENCY_TTL = Duration.ofMinutes(2);

    private static final Metric USAGE_METRIC_API_CALLS = Metric.of("api_calls");
    private static final long USAGE_QUANTITY = 1L;
    // Mirrors PaymentResult's success status; returned by the pay guard when an invoice is already PAID.
    private static final String PAYMENT_SUCCEEDED = "succeeded";

    private final InvoiceRepositoryPort invoiceRepository;
    private final PaymentPort paymentPort;
    private final SubscriptionGatewayPort subscriptionGateway;
    private final RateLimiterPort rateLimiter;
    private final RecordUsageChargeUseCase recordUsageChargeUseCase;
    private final IdempotencyStorePort idempotencyStore;

    @Override
    @Transactional
    public Invoice create(CreateInvoiceCommand command) {
        return idempotent(
                command.idempotencyKey(),
                fingerprint(String.valueOf(command.subscriptionId()), String.valueOf(command.customerId()),
                        String.valueOf(command.amount()), command.currency(), command.status(),
                        String.valueOf(command.issuedAt()), String.valueOf(command.dueAt())),
                () -> doCreate(command),
                invoice -> invoice.id().value().toString(),
                result -> invoiceRepository.findByIdForUpdate(InvoiceId.of(UUID.fromString(result)))
                        .orElseThrow(() -> new IdempotencyConflictException(
                                "The idempotent result is no longer available; retry with a new key")));
    }

    private Invoice doCreate(CreateInvoiceCommand command) {
        SubscriptionSnapshot subscription =
                subscriptionGateway.getSubscription(SubscriptionId.of(command.subscriptionId()));

        if (!subscription.isActive()) {
            throw new InvalidSubscriptionStateException(
                    "Cannot create invoice for inactive subscription"
            );
        }

        Invoice invoice = Invoice.create(
                SubscriptionId.of(command.subscriptionId()),
                CustomerId.of(command.customerId()),
                Money.of(command.amount(), command.currency()),
                parseStatus(command.status()),
                command.issuedAt(),
                command.dueAt()
        );

        return invoiceRepository.save(invoice);
    }

    @Override
    @Transactional
    public String pay(PayInvoiceCommand command) {
        return idempotent(
                command.idempotencyKey(),
                fingerprint(String.valueOf(command.invoiceId()), command.paymentMethodId()),
                () -> doPay(command),
                status -> status,
                result -> result);
    }

    private String doPay(PayInvoiceCommand command) {
        InvoiceId invoiceId = InvoiceId.of(command.invoiceId());

        rateLimiter.checkPayInvoice(invoiceId);

        // Pessimistic write lock: serialize concurrent pay attempts on the SAME invoice so they
        // cannot drive two Stripe charges or a lost status transition.
        Invoice invoice = loadInvoiceForUpdate(invoiceId);

        // The first tx to win the lock and commit PAID means the next waiter observes PAID and
        // returns success without charging again.
        if (invoice.status() == InvoiceStatus.PAID) {
            return PAYMENT_SUCCEEDED;
        }

        try {
            PaymentResult result = paymentPort.pay(invoice, command.paymentMethodId());

            if (result.isSuccessful()) {
                invoice.markPaid();
                invoiceRepository.save(invoice);
                recordUsageCharge(invoice);
            }

            return result.status();

        } catch (RuntimeException e) {
            invoice.markFailed();
            invoiceRepository.save(invoice);

            throw new PaymentFailedException(
                    "Payment failed for invoice " + invoiceId + e
            );
        }
    }

    @Override
    @Transactional
    public void createInitial(CreateInitialInvoiceCommand command) {
        SubscriptionId subscriptionId = SubscriptionId.of(command.subscriptionId());

        invoiceRepository.findBySubscriptionId(subscriptionId)
                .ifPresent(existing -> {
                    throw new InvalidSubscriptionStateException(
                            "Invoice already exists for subscription " + subscriptionId
                    );
                });

        Invoice invoice = Invoice.issueInitial(
                subscriptionId,
                CustomerId.of(command.customerId())
        );

        invoiceRepository.save(invoice);
    }

    @Override
    @Transactional
    public void handle(SubscriptionUpdateCommand command) {
        SubscriptionId subscriptionId = SubscriptionId.of(command.subscriptionId());

        switch (command.status()) {
            case ACTIVE -> activateInvoice(subscriptionId);
            case CANCELED, EXPIRED -> failInvoice(subscriptionId);
            case TRIALING, PAST_DUE -> {
                // no invoice change for these transitions
            }
        }
    }

    private void activateInvoice(SubscriptionId subscriptionId) {
        updateInvoiceForSubscription(subscriptionId, Invoice::activate);
    }

    private void failInvoice(SubscriptionId subscriptionId) {
        updateInvoiceForSubscription(subscriptionId, Invoice::markFailed);
    }

    /** Load the subscription's invoice (if any), apply a transition, and persist it. */
    private void updateInvoiceForSubscription(SubscriptionId subscriptionId, java.util.function.Consumer<Invoice> transition) {
        invoiceRepository.findBySubscriptionId(subscriptionId)
                .ifPresent(invoice -> {
                    transition.accept(invoice);
                    invoiceRepository.save(invoice);
                });
    }

    private void recordUsageCharge(Invoice invoice) {
        Money unitPrice = invoice.amount().divide(USAGE_QUANTITY);

        recordUsageChargeUseCase.recordCharge(new RecordUsageChargeCommand(
                invoice.id(),
                USAGE_METRIC_API_CALLS,
                USAGE_QUANTITY,
                unitPrice
        ));
    }

    private Invoice loadInvoiceForUpdate(InvoiceId invoiceId) {
        return invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(
                        "Invoice not found with id: " + invoiceId
                ));
    }

    /**
     * Runs {@code operation} at most once per Idempotency-Key: a retry replays the recorded result.
     * The reservation commits independently (so a concurrent retry is rejected), and the completion
     * commits with the operation in this transaction. Without a key, the operation runs unguarded.
     */
    private <T> T idempotent(String key, String fingerprint, Supplier<T> operation,
                             Function<T, String> encode, Function<String, T> decode) {
        if (key == null || key.isBlank()) {
            return operation.get();
        }

        Optional<IdempotencyStorePort.Entry> existing = idempotencyStore.find(key);
        if (existing.isPresent()) {
            return replayStored(existing.get(), fingerprint, decode);
        }

        if (!idempotencyStore.reserve(key, fingerprint, IDEMPOTENCY_TTL)) {
            // Lost the race between find and reserve: another request owns the key.
            return idempotencyStore.find(key)
                    .map(entry -> replayStored(entry, fingerprint, decode))
                    .orElseThrow(() -> new IdempotencyConflictException(
                            "A request with this Idempotency-Key is already in progress"));
        }

        try {
            T result = operation.get();
            idempotencyStore.complete(key, encode.apply(result));
            return result;
        } catch (RuntimeException e) {
            idempotencyStore.release(key);
            throw e;
        }
    }

    private <T> T replayStored(IdempotencyStorePort.Entry entry, String fingerprint, Function<String, T> decode) {
        if (!entry.fingerprint().equals(fingerprint)) {
            throw new IdempotencyConflictException("Idempotency-Key was reused with a different request");
        }
        if (entry.status() != IdempotencyStorePort.Status.COMPLETED || entry.result() == null) {
            throw new IdempotencyConflictException(
                    "A request with this Idempotency-Key is already in progress");
        }
        return decode.apply(entry.result());
    }

    private static String fingerprint(String... parts) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(String.join("\n", parts).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private InvoiceStatus parseStatus(String status) {
        return status == null ? InvoiceStatus.DRAFT : InvoiceStatus.valueOf(status);
    }
}
