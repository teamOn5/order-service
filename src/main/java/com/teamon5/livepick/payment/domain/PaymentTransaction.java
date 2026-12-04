package com.teamon5.livepick.payment.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class PaymentTransaction {
    public enum Type { APPROVE, CANCEL }
    public enum Status { PROCESSING, UNKNOWN, SUCCEEDED, FAILED }

    public final UUID id;
    public final Type type;
    public final Won amount;
    public final IdempotencyKey key;
    public final String reason;
    public final UUID parentTransactionId;
    public final Instant createdAt;
    public final Status status;
    public final Instant updatedAt;

    PaymentTransaction(UUID id, Type type, Won amount, IdempotencyKey key, String reason,
                       UUID parentTransactionId, Instant createdAt, Status status, Instant updatedAt) {
        this.id = id;
        this.type = type;
        this.amount = amount;
        this.key = key;
        this.reason = reason;
        this.parentTransactionId = parentTransactionId;
        this.createdAt = createdAt;
        this.status = status;
        this.updatedAt = updatedAt;
    }

    PaymentTransaction result(Status next, Instant at) {
        Objects.requireNonNull(next);
        Objects.requireNonNull(at);
        if (next == status) return this;
        if (status == Status.SUCCEEDED || status == Status.FAILED || next == Status.PROCESSING)
            throw new IllegalStateException("Invalid transaction status change");
        if (at.isBefore(updatedAt)) throw new IllegalArgumentException("Invalid timestamp");
        return new PaymentTransaction(id, type, amount, key, reason, parentTransactionId, createdAt, next, at);
    }
}
