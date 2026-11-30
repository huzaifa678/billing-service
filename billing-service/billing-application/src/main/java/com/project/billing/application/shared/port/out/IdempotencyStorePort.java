package com.project.billing.application.shared.port.out;

import java.time.Duration;
import java.util.Optional;

/**
 * Outbound port for request idempotency on unsafe, side-effecting operations (invoice create and
 * pay). The key (the forwarded {@code Idempotency-Key}) is reserved before the work starts and
 * completed with an encoded result afterwards, so a retry replays the recorded result rather than
 * re-running.
 *
 * <p>{@link #reserve} and {@link #release} must commit independently of the caller's transaction
 * (so a concurrent retry observes the reservation, and a failed run's reservation is dropped even
 * when the caller rolls back). {@link #complete} joins the caller's transaction, so the completion
 * and the work it records commit atomically.
 */
public interface IdempotencyStorePort {

    enum Status { IN_PROGRESS, COMPLETED }

    /** A stored idempotency entry. {@code result} is set only once {@link Status#COMPLETED}. */
    record Entry(String key, String fingerprint, Status status, String result) {}

    /** The stored entry for {@code key}, or empty if none exists or an IN_PROGRESS one has expired. */
    Optional<Entry> find(String key);

    /**
     * Insert an IN_PROGRESS reservation for {@code key} iff none exists (or the existing one has
     * expired and can be reclaimed). Returns true if this caller won the reservation.
     */
    boolean reserve(String key, String fingerprint, Duration ttl);

    /** Mark the reservation COMPLETED and store the encoded result a retry should replay. */
    void complete(String key, String result);

    /** Drop the reservation (on failure) so the operation can be retried. */
    void release(String key);
}
