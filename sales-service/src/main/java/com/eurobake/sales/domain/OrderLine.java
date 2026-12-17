package com.eurobake.sales.domain;

import com.eurobake.common.persistence.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** A sold line, priced by the inventory service at the moment stock was taken. */
@Entity
@Table(name = "order_line")
public class OrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private SalesOrder order;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "product_name", nullable = false, length = 160)
    private String productName;

    @Column(name = "batch_id")
    private Long batchId;

    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal unitPrice;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 2)
    @Convert(converter = MoneyConverter.class)
    private BigDecimal lineTotal;

    protected OrderLine() {
    }

    public OrderLine(Long productId, String productName, Long batchId, LocalDate expiresOn, int quantity,
                     BigDecimal unitPrice) {
        this.productId = productId;
        this.productName = productName;
        this.batchId = batchId;
        this.expiresOn = expiresOn;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2);
    }

    void attachTo(SalesOrder owner) {
        this.order = owner;
    }

    public Long getId() {
        return id;
    }

    public Long getProductId() {
        return productId;
    }

    public String getProductName() {
        return productName;
    }

    public Long getBatchId() {
        return batchId;
    }

    public LocalDate getExpiresOn() {
        return expiresOn;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }
}
