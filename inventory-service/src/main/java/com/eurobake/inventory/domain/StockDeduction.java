package com.eurobake.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/**
 * The idempotency record for one checkout. A request id is used at most once: replays return the
 * original result, and a reversal that arrives first leaves a tombstone so a late deduction fails.
 */
@Entity
@Table(name = "stock_deduction")
public class StockDeduction {

    public enum Status { APPLIED, REVERSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false, unique = true, length = 64)
    private String requestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "reversed_at")
    private Instant reversedAt;

    @Version
    private long version;

    protected StockDeduction() {
    }

    private StockDeduction(String requestId, Status status, Instant now) {
        this.requestId = requestId;
        this.status = status;
        this.createdAt = now;
        this.reversedAt = status == Status.REVERSED ? now : null;
    }

    public static StockDeduction applied(String requestId, Instant now) {
        return new StockDeduction(requestId, Status.APPLIED, now);
    }

    public static StockDeduction tombstone(String requestId, Instant now) {
        return new StockDeduction(requestId, Status.REVERSED, now);
    }

    public void reverse(Instant now) {
        status = Status.REVERSED;
        reversedAt = now;
    }

    public String getRequestId() {
        return requestId;
    }

    public Status getStatus() {
        return status;
    }
}
