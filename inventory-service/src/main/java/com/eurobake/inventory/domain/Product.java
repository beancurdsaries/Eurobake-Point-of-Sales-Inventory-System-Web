package com.eurobake.inventory.domain;

import com.eurobake.common.persistence.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/** A product on the shelf. Stock lives in {@link StockBatch}; on-hand totals are computed, never stored. */
@Entity
@Table(name = "product")
public class Product {

    public enum Status { ACTIVE, ARCHIVED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 160)
    private String name;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal unitPrice;

    @Column(name = "critical_level", nullable = false)
    private int criticalLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status = Status.ACTIVE;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Product() {
    }

    public Product(String name, BigDecimal unitPrice, int criticalLevel, Instant now) {
        this.createdAt = now;
        update(name, unitPrice, criticalLevel, now);
    }

    public void update(String newName, BigDecimal newPrice, int newCriticalLevel, Instant now) {
        this.name = newName.trim();
        this.unitPrice = newPrice.setScale(2, RoundingMode.UNNECESSARY);
        this.criticalLevel = newCriticalLevel;
        this.updatedAt = now;
    }

    public void archive(Instant now) {
        status = Status.ARCHIVED;
        updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getCriticalLevel() {
        return criticalLevel;
    }

    public Status getStatus() {
        return status;
    }
}
