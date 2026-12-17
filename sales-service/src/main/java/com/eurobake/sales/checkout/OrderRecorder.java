package com.eurobake.sales.checkout;

import com.eurobake.common.audit.AuditTrail;
import com.eurobake.sales.checkout.SalesDtos.OrderView;
import com.eurobake.sales.domain.OrderLine;
import com.eurobake.sales.domain.Payment;
import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.domain.SalesRepositories.SalesOrderRepository;
import com.eurobake.sales.inventory.InventoryClient.Deduction;
import com.eurobake.sales.payment.PaymentProcessor.ChargeResult;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;

/**
 * The local transactions of the checkout saga. Each step commits on its own, so the order row
 * always shows how far a checkout got, even if the process stops between two remote calls.
 */
@Component
class OrderRecorder {

    /** @param existing an earlier attempt with the same request id, or empty if this call claimed it */
    record Claim(SalesOrder order, Optional<SalesOrder> existing) {
    }

    private final SalesOrderRepository orders;
    private final AuditTrail audit;
    private final Clock clock;

    OrderRecorder(SalesOrderRepository orders, AuditTrail audit, Clock clock) {
        this.orders = orders;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Claims the idempotency key by inserting a PENDING order. The insert commits in the repository's
     * own transaction, so a concurrent retry sees it; the unique index settles exact races.
     */
    Claim claim(String requestId, Long cashierId, String cashier) {
        Optional<SalesOrder> existing = orders.findByRequestId(requestId);
        if (existing.isPresent()) {
            return new Claim(existing.get(), existing);
        }
        try {
            SalesOrder pending = orders.saveAndFlush(SalesOrder.pending(requestId, cashierId, cashier, clock.instant()));
            return new Claim(pending, Optional.empty());
        } catch (DataIntegrityViolationException raced) {
            SalesOrder winner = orders.findByRequestId(requestId).orElseThrow(() -> raced);
            return new Claim(winner, Optional.of(winner));
        }
    }

    @Transactional(readOnly = true)
    OrderView view(Long orderId) {
        return OrderView.of(orders.findDetailed(orderId).orElseThrow());
    }

    @Transactional
    void stockHeld(Long orderId) {
        orders.findById(orderId).orElseThrow().stockHeld();
    }

    @Transactional
    @CacheEvict(cacheNames = ReportService.SUMMARY_CACHE, allEntries = true)
    OrderView complete(Long orderId, Deduction deduction, ChargeResult charge) {
        SalesOrder order = orders.findDetailed(orderId).orElseThrow();
        deduction.lines().forEach(l -> order.addLine(new OrderLine(l.productId(), l.productName(), l.batchId(),
                l.expiresOn(), l.quantity(), l.unitPrice())));
        order.paid(Payment.captured(charge, clock.instant()), clock.instant());
        audit.record(order.getCashierUsername(), "Order #" + order.getId() + " paid by " + charge.method()
                + (charge.cardLast4() == null ? "" : " ****" + charge.cardLast4()) + ", PHP " + order.getTotal());
        return OrderView.of(order);
    }

    @Transactional
    void failed(Long orderId, String reason, SalesOrder.StockState stock) {
        SalesOrder order = orders.findById(orderId).orElseThrow();
        order.failed(reason, stock, clock.instant());
        audit.record(order.getCashierUsername(), "Checkout " + order.getRequestId() + " failed: " + reason
                + (stock == SalesOrder.StockState.RELEASE_PENDING ? " (stock release pending)" : ""));
    }

    @Transactional
    void stockReleased(Long orderId) {
        orders.findById(orderId).orElseThrow().stockReleased();
    }

    @Transactional
    @CacheEvict(cacheNames = ReportService.SUMMARY_CACHE, allEntries = true)
    OrderView refunded(Long orderId, String by, String reason) {
        SalesOrder order = orders.findDetailed(orderId).orElseThrow();
        order.refunded(by, reason, clock.instant());
        audit.record(by, "Refunded order #" + orderId + " (PHP " + order.getTotal() + "): " + reason);
        return OrderView.of(order);
    }
}
