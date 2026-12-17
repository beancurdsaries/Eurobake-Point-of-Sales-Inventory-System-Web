package com.eurobake.sales.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public final class SalesRepositories {

    private SalesRepositories() {
    }

    public interface MethodTotal {
        com.eurobake.sales.payment.PaymentMethod getMethod();

        long getOrders();

        BigDecimal getAmount();
    }

    public interface ProductTotal {
        Long getProductId();

        String getProductName();

        long getQuantity();

        BigDecimal getRevenue();
    }

    public interface CashierTotal {
        String getCashier();

        long getOrders();

        BigDecimal getRevenue();
    }

    public interface RefundTotal {
        long getOrders();

        BigDecimal getAmount();
    }

    public interface OrderTotal {
        Instant getCreatedAt();

        BigDecimal getTotal();
    }

    public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {

        Optional<SalesOrder> findByRequestId(String requestId);

        @Query("""
                select o from SalesOrder o left join fetch o.payment left join fetch o.lines
                where o.id = :id""")
        Optional<SalesOrder> findDetailed(@Param("id") Long id);

        @Query(value = """
                select o from SalesOrder o left join fetch o.payment
                where o.createdAt >= :from and o.createdAt < :to
                  and (:status is null or o.status = :status)
                  and (:cashier is null or o.cashierUsername = :cashier)
                order by o.createdAt desc, o.id desc""",
                countQuery = """
                select count(o) from SalesOrder o
                where o.createdAt >= :from and o.createdAt < :to
                  and (:status is null or o.status = :status)
                  and (:cashier is null or o.cashierUsername = :cashier)""")
        Page<SalesOrder> search(@Param("from") Instant from, @Param("to") Instant to,
                                @Param("status") SalesOrder.Status status, @Param("cashier") String cashier,
                                Pageable pageable);

        List<SalesOrder> findByStockState(SalesOrder.StockState state, Limit limit);

        @Query("""
                select o.createdAt as createdAt, o.total as total from SalesOrder o
                where o.status = com.eurobake.sales.domain.SalesOrder.Status.PAID
                  and o.createdAt >= :from and o.createdAt < :to""")
        List<OrderTotal> paidTotals(@Param("from") Instant from, @Param("to") Instant to);

        @Query("""
                select p.method as method, count(o) as orders, sum(p.amount) as amount
                from Payment p join p.order o
                where o.status = com.eurobake.sales.domain.SalesOrder.Status.PAID
                  and o.createdAt >= :from and o.createdAt < :to
                group by p.method order by p.method""")
        List<MethodTotal> byMethod(@Param("from") Instant from, @Param("to") Instant to);

        @Query("""
                select l.productId as productId, l.productName as productName,
                       sum(l.quantity) as quantity, sum(l.lineTotal) as revenue
                from OrderLine l join l.order o
                where o.status = com.eurobake.sales.domain.SalesOrder.Status.PAID
                  and o.createdAt >= :from and o.createdAt < :to
                group by l.productId, l.productName
                order by sum(l.lineTotal) desc, l.productName""")
        List<ProductTotal> byProduct(@Param("from") Instant from, @Param("to") Instant to);

        @Query("""
                select o.cashierUsername as cashier, count(o) as orders, sum(o.total) as revenue
                from SalesOrder o
                where o.status = com.eurobake.sales.domain.SalesOrder.Status.PAID
                  and o.createdAt >= :from and o.createdAt < :to
                group by o.cashierUsername order by sum(o.total) desc""")
        List<CashierTotal> byCashier(@Param("from") Instant from, @Param("to") Instant to);

        @Query("""
                select count(o) as orders, coalesce(sum(o.total), 0) as amount
                from SalesOrder o
                where o.status = com.eurobake.sales.domain.SalesOrder.Status.REFUNDED
                  and o.refundedAt >= :from and o.refundedAt < :to""")
        RefundTotal refunds(@Param("from") Instant from, @Param("to") Instant to);
    }
}
