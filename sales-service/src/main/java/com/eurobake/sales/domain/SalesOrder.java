package com.eurobake.sales.domain;

import com.eurobake.common.persistence.MoneyConverter;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * One checkout attempt. The row is written first as PENDING to claim the client's request id
 * (the idempotency key), and then moves to PAID or FAILED. {@code stockState} tracks the saga's
 * hold on inventory so a failed compensation is retried instead of forgotten.
 */
@Entity
@Table(name = "sales_order")
public class SalesOrder {

    public enum Status { PENDING, PAID, FAILED, REFUNDED }

    public enum StockState { NONE, HELD, RELEASED, RELEASE_PENDING }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false, unique = true, length = 64)
    private String requestId;

    @Column(name = "cashier_id")
    private Long cashierId;

    @Column(name = "cashier_username", nullable = false, length = 64)
    private String cashierUsername;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Enumerated(EnumType.STRING)
    @Column(name = "stock_state", nullable = false, length = 16)
    private StockState stockState = StockState.NONE;

    @Column(nullable = false, precision = 14, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal total = BigDecimal.ZERO.setScale(2);

    @Column(name = "item_count", nullable = false)
    private int itemCount;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @Column(name = "refunded_by", length = 64)
    private String refundedBy;

    @Column(name = "refund_reason", length = 255)
    private String refundReason;

    @Version
    private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();

    @OneToOne(mappedBy = "order", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private Payment payment;

    protected SalesOrder() {
    }

    public static SalesOrder pending(String requestId, Long cashierId, String cashierUsername, Instant now) {
        SalesOrder order = new SalesOrder();
        order.requestId = requestId;
        order.cashierId = cashierId;
        order.cashierUsername = cashierUsername;
        order.status = Status.PENDING;
        order.createdAt = now;
        return order;
    }

    public void stockHeld() {
        stockState = StockState.HELD;
    }

    public void addLine(OrderLine line) {
        line.attachTo(this);
        lines.add(line);
        itemCount += line.getQuantity();
        total = total.add(line.getLineTotal());
    }

    public void paid(Payment captured, Instant now) {
        if (status != Status.PENDING) {
            throw new IllegalStateException("Order " + id + " is " + status);
        }
        captured.attachTo(this);
        this.payment = captured;
        this.status = Status.PAID;
        this.completedAt = now;
    }

    public void failed(String reason, StockState stock, Instant now) {
        this.status = Status.FAILED;
        this.failureReason = reason == null ? null : reason.length() > 255 ? reason.substring(0, 255) : reason;
        this.stockState = stock;
        this.completedAt = now;
    }

    public void stockReleased() {
        stockState = StockState.RELEASED;
    }

    public void refunded(String by, String reason, Instant now) {
        status = Status.REFUNDED;
        stockState = StockState.RELEASED;
        refundedBy = by;
        refundReason = reason;
        refundedAt = now;
        payment.refunded(now);
    }

    public Long getId() {
        return id;
    }

    public String getRequestId() {
        return requestId;
    }

    public Long getCashierId() {
        return cashierId;
    }

    public String getCashierUsername() {
        return cashierUsername;
    }

    public Status getStatus() {
        return status;
    }

    public StockState getStockState() {
        return stockState;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public int getItemCount() {
        return itemCount;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getRefundedAt() {
        return refundedAt;
    }

    public String getRefundedBy() {
        return refundedBy;
    }

    public String getRefundReason() {
        return refundReason;
    }

    public List<OrderLine> getLines() {
        return lines;
    }

    public Payment getPayment() {
        return payment;
    }

    /** Demo history only: backdates an imported order. */
    public void backdate(Instant at) {
        createdAt = at;
        completedAt = at;
    }
}
