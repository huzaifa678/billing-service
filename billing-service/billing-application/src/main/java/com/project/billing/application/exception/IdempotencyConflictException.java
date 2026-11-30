package com.project.billing.application.exception;

/**
 * Raised when an idempotent request cannot be satisfied right now: another request with the same
 * {@code Idempotency-Key} is still in progress, or the key was reused with a different request.
 * Adapters map this to HTTP 409 Conflict.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String message) {
        super(message);
    }
}
