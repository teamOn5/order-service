package com.teamon5.livepick.payment.domain;

import java.time.Instant;
import java.util.*;
import com.teamon5.livepick.payment.domain.PaymentTransaction.Type;
import com.teamon5.livepick.payment.domain.PaymentTransaction.Status;

public final class Payment {
    public enum State { READY, PROCESSING, FAILED, APPROVED, PARTIALLY_CANCELED, CANCELED }

    public final UUID id;
    public final UUID orderId;
    public final String pgOrderId;
    public final Won amount;
    private final Map<IdempotencyKey, PaymentTransaction> history = new LinkedHashMap<>();
    private String paymentKey;

    public Payment(UUID id, UUID orderId, String pgOrderId, Won amount) {
        this.id = Objects.requireNonNull(id);
        this.orderId = Objects.requireNonNull(orderId);
        if (pgOrderId == null || pgOrderId.isBlank() || amount.value == 0)
            throw new IllegalArgumentException("PG order ID and positive amount required");
        this.pgOrderId = pgOrderId;
        this.amount = amount;
    }

    public List<PaymentTransaction> transactions() { return List.copyOf(history.values()); }
    public Optional<String> paymentKey() { return Optional.ofNullable(paymentKey); }

    public PaymentTransaction approve(IdempotencyKey key, Won requested, String pgPaymentKey, Instant at) {
        if (!amount.equals(requested) || pgPaymentKey == null || pgPaymentKey.isBlank())
            throw new IllegalArgumentException("Invalid approval");
        if (paymentKey != null && !paymentKey.equals(pgPaymentKey))
            throw new IllegalStateException("Different PG payment key");
        PaymentTransaction tx = start(Type.APPROVE, key, requested, null, at);
        paymentKey = pgPaymentKey;
        return tx;
    }

    public PaymentTransaction cancel(IdempotencyKey key, Won requested, String reason, Instant at) {
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Cancellation reason required");
        return start(Type.CANCEL, key, requested, reason, at);
    }

    private PaymentTransaction start(Type type, IdempotencyKey key, Won requested, String reason, Instant at) {
        Objects.requireNonNull(key);
        Objects.requireNonNull(at);
        PaymentTransaction previous = history.get(key);
        if (previous != null) {
            if (previous.type != type || !previous.amount.equals(requested) || !Objects.equals(previous.reason, reason))
                throw new IllegalStateException("Idempotency key conflict");
            return previous;
        }
        UUID parent = null;
        if (type == Type.APPROVE) {
            if (!history.isEmpty()) throw new IllegalStateException("Approval already attempted");
        } else {
            PaymentTransaction approval = approval();
            if (approval == null || approval.status != Status.SUCCEEDED)
                throw new IllegalStateException("Approved payment required");
            if (requested.value <= 0 || requested.value > amount.value - canceled(true))
                throw new IllegalArgumentException("Invalid cancellation amount");
            parent = approval.id;
        }
        PaymentTransaction tx = new PaymentTransaction(UUID.randomUUID(), type, requested, key, reason,
                parent, at, Status.PROCESSING, at);
        history.put(key, tx);
        return tx;
    }

    public void recordResult(IdempotencyKey key, Status result, Instant at) {
        PaymentTransaction tx = Objects.requireNonNull(history.get(key), "Unknown transaction");
        history.put(key, tx.result(result, at));
    }

    private PaymentTransaction approval() {
        return history.values().stream().filter(t -> t.type == Type.APPROVE).findFirst().orElse(null);
    }

    private long canceled(boolean includePending) {
        return history.values().stream().filter(t -> t.type == Type.CANCEL)
                .filter(t -> t.status == Status.SUCCEEDED || (includePending && t.status != Status.FAILED))
                .mapToLong(t -> t.amount.value).sum();
    }

    public Won canceledAmount() { return new Won(canceled(false)); }

    public State state() {
        PaymentTransaction tx = approval();
        if (tx == null) return State.READY;
        if (tx.status == Status.FAILED) return State.FAILED;
        if (tx.status != Status.SUCCEEDED) return State.PROCESSING;
        long canceled = canceled(false);
        if (canceled == amount.value) return State.CANCELED;
        return canceled == 0 ? State.APPROVED : State.PARTIALLY_CANCELED;
    }
}
