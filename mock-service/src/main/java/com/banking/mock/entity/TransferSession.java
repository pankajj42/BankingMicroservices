package com.banking.mock.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "transfer_sessions")
public class TransferSession {

    @Id
    private UUID id;

    @Column(name = "from_account_ref", nullable = false, length = 255)
    private String fromAccountRef;

    @Column(name = "to_account_ref", nullable = false, length = 255)
    private String toAccountRef;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MockSessionStatus status;

    @Column(name = "callback_url", length = 500)
    private String callbackUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "forced_status", length = 20)
    private MockSessionStatus forcedStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (status == null) {
            status = MockSessionStatus.PENDING;
        }
        OffsetDateTime now = OffsetDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getFromAccountRef() {
        return fromAccountRef;
    }

    public void setFromAccountRef(String fromAccountRef) {
        this.fromAccountRef = fromAccountRef;
    }

    public String getToAccountRef() {
        return toAccountRef;
    }

    public void setToAccountRef(String toAccountRef) {
        this.toAccountRef = toAccountRef;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public MockSessionStatus getStatus() {
        return status;
    }

    public void setStatus(MockSessionStatus status) {
        this.status = status;
    }

    public String getCallbackUrl() {
        return callbackUrl;
    }

    public void setCallbackUrl(String callbackUrl) {
        this.callbackUrl = callbackUrl;
    }

    public MockSessionStatus getForcedStatus() {
        return forcedStatus;
    }

    public void setForcedStatus(MockSessionStatus forcedStatus) {
        this.forcedStatus = forcedStatus;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

