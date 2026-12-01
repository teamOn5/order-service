package com.teamon5.livepick.payment.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import com.teamon5.livepick.payment.domain.Payment;

import java.time.LocalDateTime;

@Entity
@Table(name = "payments", uniqueConstraints = {
    @UniqueConstraint(name = "uk_payment_uuid", columnNames = "payment_uuid"),
    @UniqueConstraint(name = "uk_payment_pg_order_id", columnNames = "pg_order_id"),
    @UniqueConstraint(name = "uk_payment_pg_payment_key", columnNames = "payment_key")
}, indexes = @Index(name = "ix_payment_order_uuid", columnList = "order_uuid"))
public class PaymentJpaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id")
    private Long id;

    @Column(name = "payment_uuid", nullable = false, columnDefinition = "CHAR(36)")
    private String publicId;

    @Column(name = "order_uuid", nullable = false, columnDefinition = "CHAR(36)")
    private String orderUuid;

    @Column(name = "pg_order_id", nullable = false, length = 64)
    private String pgOrderId;

    @Column(name = "payment_key", length = 200)
    private String paymentKey;

    @Column(name = "total_amount", nullable = false)
    private long totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private Payment.State status = Payment.State.READY;

    @Column(name = "receipt_url", length = 2048)
    private String receiptUrl;

    @Column(name = "method", length = 50)
    private String method;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected PaymentJpaEntity() {
    }

    public Long getId() {
        return id;
    }

    public String getPublicId() {
        return publicId;
    }

    public String getOrderUuid() {
        return orderUuid;
    }

    public String getPgOrderId() {
        return pgOrderId;
    }

    public String getPaymentKey() {
        return paymentKey;
    }

    public long getTotalAmount() {
        return totalAmount;
    }

    public Payment.State getStatus() {
        return status;
    }

    public String getReceiptUrl() {
        return receiptUrl;
    }

    public String getMethod() {
        return method;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
