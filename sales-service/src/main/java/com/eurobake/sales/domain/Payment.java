package com.eurobake.sales.domain;

import com.eurobake.common.persistence.MoneyConverter;
import com.eurobake.sales.payment.PaymentMethod;
import com.eurobake.sales.payment.PaymentProcessor.ChargeResult;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * The captured payment for an order. Card numbers and security codes are never stored: only the
 * brand, the last four digits and the gateway's references.
 */
@Entity
@Table(name = "payment")
public class Payment {

    public enum Status { CAPTURED, REFUNDED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", unique = true)
    private SalesOrder order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Column(nullable = false, precision = 14, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal amount;

    @Column(precision = 14, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal tendered;

    @Column(name = "change_due", precision = 14, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal changeDue;

    @Column(name = "card_brand", length = 16)
    private String cardBrand;

    @Column(name = "card_last4", length = 4)
    private String cardLast4;

    @Column(name = "auth_code", length = 16)
    private String authCode;

    @Column(name = "provider_reference", nullable = false, length = 64)
    private String providerReference;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    protected Payment() {
    }

    public static Payment captured(ChargeResult charge, Instant now) {
        Payment payment = new Payment();
        payment.method = charge.method();
        payment.status = Status.CAPTURED;
        payment.amount = charge.amount();
        payment.tendered = charge.tendered();
        payment.changeDue = charge.change();
        payment.cardBrand = charge.cardBrand();
        payment.cardLast4 = charge.cardLast4();
        payment.authCode = charge.authCode();
        payment.providerReference = charge.providerReference();
        payment.createdAt = now;
        return payment;
    }

    void attachTo(SalesOrder owner) {
        this.order = owner;
    }

    void refunded(Instant now) {
        status = Status.REFUNDED;
        refundedAt = now;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public Status getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getTendered() {
        return tendered;
    }

    public BigDecimal getChangeDue() {
        return changeDue;
    }

    public String getCardBrand() {
        return cardBrand;
    }

    public String getCardLast4() {
        return cardLast4;
    }

    public String getAuthCode() {
        return authCode;
    }

    public String getProviderReference() {
        return providerReference;
    }

    public Instant getRefundedAt() {
        return refundedAt;
    }
}
