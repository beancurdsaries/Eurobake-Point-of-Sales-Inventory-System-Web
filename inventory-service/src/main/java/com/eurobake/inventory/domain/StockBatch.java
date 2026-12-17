package com.eurobake.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.LocalDate;

/**
 * Units of one product received on one day with one expiry date. The expiry date is the first day
 * the batch can no longer be sold. Rows are kept at zero so the ledger can always point at them.
 */
@Entity
@Table(name = "stock_batch", uniqueConstraints = @UniqueConstraint(
        name = "uq_stock_batch", columnNames = {"product_id", "received_on", "expires_on"}))
public class StockBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "received_on", nullable = false)
    private LocalDate receivedOn;

    @Column(name = "expires_on", nullable = false)
    private LocalDate expiresOn;

    @Column(nullable = false)
    private int quantity;

    @Version
    private long version;

    protected StockBatch() {
    }

    public StockBatch(Product product, LocalDate receivedOn, LocalDate expiresOn) {
        this.product = product;
        this.receivedOn = receivedOn;
        this.expiresOn = expiresOn;
    }

    public boolean isSellableOn(LocalDate today) {
        return quantity > 0 && !receivedOn.isAfter(today) && expiresOn.isAfter(today);
    }

    public boolean isExpiredOn(LocalDate today) {
        return !expiresOn.isAfter(today);
    }

    public void add(int units) {
        if (units <= 0) {
            throw new IllegalArgumentException("units must be positive");
        }
        quantity += units;
    }

    public void take(int units) {
        if (units <= 0 || units > quantity) {
            throw new IllegalArgumentException("cannot take " + units + " of " + quantity);
        }
        quantity -= units;
    }

    /** @return the units removed */
    public int clear() {
        int removed = quantity;
        quantity = 0;
        return removed;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public LocalDate getReceivedOn() {
        return receivedOn;
    }

    public LocalDate getExpiresOn() {
        return expiresOn;
    }

    public int getQuantity() {
        return quantity;
    }
}
