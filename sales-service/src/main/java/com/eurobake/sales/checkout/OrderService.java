package com.eurobake.sales.checkout;

import com.eurobake.common.error.BusinessException;
import com.eurobake.common.security.CurrentUser;
import com.eurobake.common.web.PageResponse;
import com.eurobake.sales.checkout.SalesDtos.OrderSummary;
import com.eurobake.sales.checkout.SalesDtos.OrderView;
import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.domain.SalesRepositories.SalesOrderRepository;
import com.eurobake.sales.inventory.InventoryClient;
import com.eurobake.sales.payment.PaymentProcessorRegistry;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Order lookups for receipts and history, and refunds, which reverse a sale end to end. */
@Service
public class OrderService {

    private final SalesOrderRepository orders;
    private final OrderRecorder recorder;
    private final InventoryClient inventory;
    private final PaymentProcessorRegistry processors;
    private final Clock clock;

    public OrderService(SalesOrderRepository orders, OrderRecorder recorder, InventoryClient inventory,
                        PaymentProcessorRegistry processors, Clock clock) {
        this.orders = orders;
        this.recorder = recorder;
        this.inventory = inventory;
        this.processors = processors;
        this.clock = clock;
    }

    /** Cashiers see only their own orders; administrators see everyone's. */
    @Transactional(readOnly = true)
    public PageResponse<OrderSummary> search(LocalDate from, LocalDate to, SalesOrder.Status status, String cashier,
                                             int page, int size, CurrentUser user) {
        ZoneId zone = clock.getZone();
        LocalDate today = LocalDate.now(clock);
        Instant start = (from == null ? today.minusDays(30) : from).atStartOfDay(zone).toInstant();
        Instant end = (to == null ? today : to).plusDays(1).atStartOfDay(zone).toInstant();
        String who = user.isAdmin() ? blankToNull(cashier) : user.username();
        return PageResponse.of(orders.search(start, end, status, who,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100))), OrderSummary::of);
    }

    @Transactional(readOnly = true)
    public OrderView find(long id, CurrentUser user) {
        SalesOrder order = orders.findDetailed(id).orElseThrow(() -> BusinessException.notFound("Order #" + id));
        if (!user.isAdmin() && !order.getCashierUsername().equals(user.username())) {
            throw BusinessException.notFound("Order #" + id);
        }
        return OrderView.of(order);
    }

    /**
     * Returns the stock, then the money, then marks the order. Each step is idempotent, so an
     * administrator can simply retry a refund that was interrupted.
     */
    public OrderView refund(long id, String reason, CurrentUser admin) {
        OrderView order = recorder.view(findOrThrow(id));
        if (order.status() == SalesOrder.Status.REFUNDED) {
            return order;
        }
        if (order.status() != SalesOrder.Status.PAID) {
            throw BusinessException.conflict("NOT_REFUNDABLE", "Only paid orders can be refunded.");
        }
        inventory.reverse(order.requestId(), "Refund of order #" + id + ": " + reason);
        processors.forMethod(order.payment().method()).refund(order.payment().reference(), order.total());
        return recorder.refunded(id, admin.username(), reason);
    }

    private Long findOrThrow(long id) {
        return orders.findById(id).map(SalesOrder::getId).orElseThrow(() -> BusinessException.notFound("Order #" + id));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
