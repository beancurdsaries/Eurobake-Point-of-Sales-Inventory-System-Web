package com.eurobake.inventory.domain;

import com.eurobake.common.persistence.MoneyConverter;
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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Append-only stock ledger. {@code quantity} is the signed change to the batch, so the sum of a
 * batch's movements always equals its quantity. Corrections are new rows, never edits.
 */
@Entity
@Table(name = "stock_movement")
public class StockMovement {

    public enum Kind { RECEIVED, REMOVED, SOLD, RETURNED, EXPIRED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id")
    private StockBatch batch;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Kind kind;

    @Column(nullable = false)
    private int quantity;

    /** Price per unit at the time of sale; empty for other kinds. */
    @Column(name = "unit_price", precision = 12, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal unitPrice;

    /** The checkout request id for sales and returns. */
    @Column(length = 64)
    private String reference;

    @Column(nullable = false, length = 64)
    private String actor;

    @Column(length = 255)
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StockMovement() {
    }

    private StockMovement(StockBatch batch, Kind kind, int quantity, String actor, Instant at) {
        this.product = batch.getProduct();
        this.batch = batch;
        this.kind = kind;
        this.quantity = quantity;
        this.actor = actor;
        this.createdAt = at;
    }

    public static StockMovement received(StockBatch batch, int units, String actor, String note, Instant at) {
        StockMovement m = new StockMovement(batch, Kind.RECEIVED, units, actor, at);
        m.note = note;
        return m;
    }

    public static StockMovement removed(StockBatch batch, int units, String actor, String reason, Instant at) {
        StockMovement m = new StockMovement(batch, Kind.REMOVED, -units, actor, at);
        m.unitPrice = batch.getProduct().getUnitPrice(); // the value lost, at the price in force
        m.note = reason;
        return m;
    }

    public static StockMovement sold(StockBatch batch, int units, BigDecimal price, String reference,
                                     String actor, Instant at) {
        StockMovement m = new StockMovement(batch, Kind.SOLD, -units, actor, at);
        m.unitPrice = price;
        m.reference = reference;
        return m;
    }

    public static StockMovement returned(StockBatch batch, int units, String reference, String actor,
                                         String note, Instant at) {
        StockMovement m = new StockMovement(batch, Kind.RETURNED, units, actor, at);
        m.reference = reference;
        m.note = note;
        return m;
    }

    public static StockMovement expired(StockBatch batch, int units, String reference, String actor,
                                        String note, Instant at) {
        StockMovement m = new StockMovement(batch, Kind.EXPIRED, -units, actor, at);
        m.unitPrice = batch.getProduct().getUnitPrice(); // the value written off, at the price in force
        m.reference = reference;
        m.note = note;
        return m;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public StockBatch getBatch() {
        return batch;
    }

    public Kind getKind() {
        return kind;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public String getReference() {
        return reference;
    }

    public String getActor() {
        return actor;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
