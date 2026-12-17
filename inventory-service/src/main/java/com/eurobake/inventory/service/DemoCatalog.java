package com.eurobake.inventory.service;

import com.eurobake.common.audit.AuditTrail;
import com.eurobake.inventory.domain.Product;
import com.eurobake.inventory.domain.Repositories.ProductRepository;
import com.eurobake.inventory.domain.Repositories.StockBatchRepository;
import com.eurobake.inventory.domain.Repositories.StockMovementRepository;
import com.eurobake.inventory.domain.StockBatch;
import com.eurobake.inventory.domain.StockMovement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * The twelve products of the desktop demo bakery. Expiry dates are relative to today, so the
 * low-stock and expiring alerts appear on purpose, and one batch is already past its date.
 */
@Component
@Profile("demo")
class DemoCatalog implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoCatalog.class);

    private record Item(String name, int price, int criticalLevel, int stock, int daysToExpiry) {
    }

    private static final Item[] ITEMS = {
            new Item("Pandesal", 5, 30, 84, 1),
            new Item("Cheese Ensaymada", 35, 12, 8, 2),
            new Item("Spanish Bread", 12, 15, 36, 2),
            new Item("Ube Cheese Roll", 25, 12, 24, 3),
            new Item("Butter Mamon", 30, 10, 20, 5),
            new Item("Banana Loaf", 145, 10, 6, 4),
            new Item("Chocolate Crinkles", 15, 15, 45, 10),
            new Item("Coconut Macaroons", 18, 12, 28, 8),
            new Item("Egg Pie Slice", 45, 10, 14, 1),
            new Item("Whole Wheat Loaf", 95, 10, 17, 6),
            new Item("Butter Cookies", 75, 10, 22, 21),
            new Item("Cashew Tarts", 40, 10, 19, 12),
    };

    private final ProductRepository products;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final AuditTrail audit;
    private final Clock clock;

    DemoCatalog(ProductRepository products, StockBatchRepository batches, StockMovementRepository movements,
                AuditTrail audit, Clock clock) {
        this.products = products;
        this.batches = batches;
        this.movements = movements;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (products.count() > 0) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        Instant now = clock.instant();
        for (Item item : ITEMS) {
            Product product = products.save(new Product(item.name(), BigDecimal.valueOf(item.price()),
                    item.criticalLevel(), now));
            receive(product, today, today.plusDays(item.daysToExpiry()), item.stock(), now);
            if (item.name().equals("Egg Pie Slice")) {
                // Picked up by the start-up expiry sweep, so the write-off history is not empty.
                receive(product, today.minusDays(5), today.minusDays(1), 3, now);
            }
        }
        audit.record("system", "Demo: received 12 bakery products");
        log.info("Demo profile: created 12 sample products");
    }

    private void receive(Product product, LocalDate received, LocalDate expires, int units, Instant now) {
        StockBatch batch = batches.save(new StockBatch(product, received, expires));
        batch.add(units);
        movements.save(StockMovement.received(batch, units, "system", "Demo opening stock", now));
    }
}
