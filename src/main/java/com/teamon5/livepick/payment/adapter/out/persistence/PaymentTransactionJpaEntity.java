package com.teamon5.livepick.payment.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import com.teamon5.livepick.payment.domain.PaymentTransaction;

import java.time.LocalDateTime;

@Entity
@Table(name = "payment_transactions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_payment_tx_idempotency", columnNames = {"payment_id", "idempotency_key"})
})
public class PaymentTransactionJpaEntity {
    @Id
    @Column(name = "transaction_id", columnDefinition = "CHAR(36)")
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private PaymentJpaEntity payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_transaction_id")
    private PaymentTransactionJpaEntity parentTransaction;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 20)
    private PaymentTransaction.Type type;

    @Column(name = "requested_amount", nullable = false)
    private long requestedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PaymentTransaction.Status status;

    @Column(name = "idempotency_key", nullable = false, length = 300)
    private String idempotencyKey;

    @Column(name = "transaction_key", length = 64)
    private String pgTransactionKey;

    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    @Column(name = "succeeded_at")
    private LocalDateTime succeededAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "fail_message", length = 510)
    private String failMessage;

    protected PaymentTransactionJpaEntity() {
    }

    public String getId() {
        return id;
    }

    public PaymentJpaEntity getPayment() {
        return payment;
    }

    public PaymentTransactionJpaEntity getParentTransaction() {
        return parentTransaction;
    }

    public PaymentTransaction.Type getType() {
        return type;
    }

    public long getRequestedAmount() {
        return requestedAmount;
    }

    public PaymentTransaction.Status getStatus() {
        return status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getPgTransactionKey() {
        return pgTransactionKey;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public LocalDateTime getSucceededAt() {
        return succeededAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public String getFailMessage() {
        return failMessage;
    }
}
