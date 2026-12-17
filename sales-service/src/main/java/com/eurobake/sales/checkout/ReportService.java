package com.eurobake.sales.checkout;

import com.eurobake.common.error.BusinessException;
import com.eurobake.sales.domain.SalesRepositories.OrderTotal;
import com.eurobake.sales.domain.SalesRepositories.RefundTotal;
import com.eurobake.sales.domain.SalesRepositories.SalesOrderRepository;
import com.eurobake.sales.payment.PaymentMethod;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sales reports for a date range in the bakery's time zone. Totals are aggregated by the database;
 * results are cached for 30 seconds and evicted whenever an order is paid or refunded.
 */
@Service
public class ReportService {

    public static final String SUMMARY_CACHE = "sales-summary";

    public record DayTotal(LocalDate date, long orders, BigDecimal revenue) {
    }

    public record MethodTotal(PaymentMethod method, long orders, BigDecimal amount) {
    }

    public record ProductTotal(Long productId, String productName, long quantity, BigDecimal revenue) {
    }

    public record CashierTotal(String cashier, long orders, BigDecimal revenue) {
    }

    public record Summary(LocalDate from, LocalDate to, long orders, BigDecimal revenue, BigDecimal averageTicket,
                          long refunds, BigDecimal refundedAmount, List<DayTotal> daily, List<MethodTotal> byMethod,
                          List<ProductTotal> topProducts, List<CashierTotal> byCashier) {
    }

    private final SalesOrderRepository orders;
    private final Clock clock;

    public ReportService(SalesOrderRepository orders, Clock clock) {
        this.orders = orders;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = SUMMARY_CACHE, key = "#from + ':' + #to")
    public Summary summary(LocalDate from, LocalDate to) {
        checkRange(from, to);
        ZoneId zone = clock.getZone();
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();

        Map<LocalDate, long[]> counts = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> revenue = new LinkedHashMap<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            counts.put(day, new long[1]);
            revenue.put(day, BigDecimal.ZERO.setScale(2));
        }
        long orderCount = 0;
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (OrderTotal order : orders.paidTotals(start, end)) {
            LocalDate day = order.getCreatedAt().atZone(zone).toLocalDate();
            counts.get(day)[0]++;
            revenue.merge(day, order.getTotal(), BigDecimal::add);
            orderCount++;
            total = total.add(order.getTotal());
        }
        List<DayTotal> daily = new ArrayList<>();
        counts.forEach((day, n) -> daily.add(new DayTotal(day, n[0], revenue.get(day))));

        RefundTotal refunds = orders.refunds(start, end);
        return new Summary(from, to, orderCount, total,
                orderCount == 0 ? BigDecimal.ZERO.setScale(2)
                        : total.divide(BigDecimal.valueOf(orderCount), 2, RoundingMode.HALF_UP),
                refunds.getOrders(), refunds.getAmount().setScale(2),
                daily,
                orders.byMethod(start, end).stream()
                        .map(m -> new MethodTotal(m.getMethod(), m.getOrders(), m.getAmount())).toList(),
                products(start, end).stream().limit(10).toList(),
                orders.byCashier(start, end).stream()
                        .map(c -> new CashierTotal(c.getCashier(), c.getOrders(), c.getRevenue())).toList());
    }

    /** Every product sold in the range, best sellers first. */
    @Transactional(readOnly = true)
    public List<ProductTotal> productsSold(LocalDate from, LocalDate to) {
        checkRange(from, to);
        ZoneId zone = clock.getZone();
        return products(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant());
    }

    private List<ProductTotal> products(Instant start, Instant end) {
        return orders.byProduct(start, end).stream()
                .map(p -> new ProductTotal(p.getProductId(), p.getProductName(), p.getQuantity(), p.getRevenue()))
                .toList();
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw BusinessException.badRequest("INVALID_RANGE", "The start date must not be after the end date.");
        }
        if (ChronoUnit.DAYS.between(from, to) > 366) {
            throw BusinessException.badRequest("RANGE_TOO_LONG", "Choose a range of at most one year.");
        }
    }
}
