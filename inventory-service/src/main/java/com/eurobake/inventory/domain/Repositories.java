package com.eurobake.inventory.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Spring Data repositories for the inventory aggregate, kept together because they share one schema. */
public final class Repositories {

    private Repositories() {
    }

    /** One row of the stock overview: on-hand counts only batches that can be sold today. */
    public interface ProductStockRow {
        Long getId();

        String getName();

        java.math.BigDecimal getUnitPrice();

        int getCriticalLevel();

        Number getOnHand();
    }

    public interface ProductRepository extends JpaRepository<Product, Long> {

        boolean existsByNameIgnoreCase(String name);

        boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

        @Query("""
                select p.id as id, p.name as name, p.unitPrice as unitPrice, p.criticalLevel as criticalLevel,
                       coalesce(sum(case when b.receivedOn <= :today and b.expiresOn > :today
                                         then b.quantity else 0 end), 0) as onHand
                from Product p left join StockBatch b on b.product = p
                where p.status = com.eurobake.inventory.domain.Product.Status.ACTIVE
                  and lower(p.name) like :pattern
                group by p.id, p.name, p.unitPrice, p.criticalLevel
                order by p.name""")
        List<ProductStockRow> stockOverview(@Param("pattern") String pattern, @Param("today") LocalDate today);
    }

    public interface StockBatchRepository extends JpaRepository<StockBatch, Long> {

        /** First-expiry-first-out: the batch that expires soonest is offered first. */
        @Query("""
                select b from StockBatch b join fetch b.product p
                where p.status = com.eurobake.inventory.domain.Product.Status.ACTIVE
                  and b.quantity > 0 and b.receivedOn <= :today and b.expiresOn > :today
                  and lower(p.name) like :pattern
                order by p.name, b.expiresOn, b.receivedOn, b.id""")
        List<StockBatch> findSellable(@Param("pattern") String pattern, @Param("today") LocalDate today, Limit limit);

        @Query("""
                select b from StockBatch b join fetch b.product p
                where p.id = :productId and b.quantity > 0
                order by b.expiresOn, b.receivedOn, b.id""")
        List<StockBatch> findInStockByProduct(@Param("productId") Long productId);

        @Query("""
                select b from StockBatch b join fetch b.product p
                where p.status = com.eurobake.inventory.domain.Product.Status.ACTIVE
                  and b.quantity > 0 and b.receivedOn <= :today and b.expiresOn > :today and b.expiresOn <= :until
                order by b.expiresOn, p.name""")
        List<StockBatch> findExpiringBetween(@Param("today") LocalDate today, @Param("until") LocalDate until);

        /** Locks in primary-key order so concurrent checkouts can never deadlock each other. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select b from StockBatch b where b.id in :ids order by b.id")
        List<StockBatch> lockAll(@Param("ids") Collection<Long> ids);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select b from StockBatch b where b.quantity > 0 and b.expiresOn <= :today order by b.id")
        List<StockBatch> lockExpired(@Param("today") LocalDate today);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("""
                select b from StockBatch b
                where b.product.id = :productId and b.receivedOn = :receivedOn and b.expiresOn = :expiresOn""")
        Optional<StockBatch> lockBatch(@Param("productId") Long productId, @Param("receivedOn") LocalDate receivedOn,
                                       @Param("expiresOn") LocalDate expiresOn);
    }

    public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

        @Query(value = """
                select m from StockMovement m join fetch m.product join fetch m.batch
                where (:productId is null or m.product.id = :productId)
                  and (:kind is null or m.kind = :kind)
                order by m.createdAt desc, m.id desc""",
                countQuery = """
                select count(m) from StockMovement m
                where (:productId is null or m.product.id = :productId)
                  and (:kind is null or m.kind = :kind)""")
        Page<StockMovement> search(@Param("productId") Long productId, @Param("kind") StockMovement.Kind kind,
                                   Pageable pageable);

        @Query("""
                select m from StockMovement m join fetch m.product join fetch m.batch
                where m.reference = :reference and m.kind = :kind order by m.batch.id""")
        List<StockMovement> findByReference(@Param("reference") String reference,
                                            @Param("kind") StockMovement.Kind kind);
    }

    public interface StockDeductionRepository extends JpaRepository<StockDeduction, Long> {

        Optional<StockDeduction> findByRequestId(String requestId);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select d from StockDeduction d where d.requestId = :requestId")
        Optional<StockDeduction> lockByRequestId(@Param("requestId") String requestId);
    }
}
