package com.eurobake.inventory.service;

import com.eurobake.common.audit.AuditTrail;
import com.eurobake.common.error.BusinessException;
import com.eurobake.common.security.CurrentUser;
import com.eurobake.common.web.PageResponse;
import com.eurobake.inventory.api.InventoryDtos.Alerts;
import com.eurobake.inventory.api.InventoryDtos.BatchView;
import com.eurobake.inventory.api.InventoryDtos.MovementView;
import com.eurobake.inventory.api.InventoryDtos.ProductRequest;
import com.eurobake.inventory.api.InventoryDtos.ProductView;
import com.eurobake.inventory.api.InventoryDtos.ReceiveStockRequest;
import com.eurobake.inventory.api.InventoryDtos.RemoveStockRequest;
import com.eurobake.inventory.api.InventoryDtos.SweepResult;
import com.eurobake.inventory.domain.Product;
import com.eurobake.inventory.domain.Repositories.ProductRepository;
import com.eurobake.inventory.domain.Repositories.ProductStockRow;
import com.eurobake.inventory.domain.Repositories.StockBatchRepository;
import com.eurobake.inventory.domain.Repositories.StockMovementRepository;
import com.eurobake.inventory.domain.StockBatch;
import com.eurobake.inventory.domain.StockMovement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Product catalogue and stock administration. Every change to a batch writes a ledger row. */
@Service
public class InventoryService {

    public static final String ALERTS_CACHE = "inventory-alerts";

    private final ProductRepository products;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final AuditTrail audit;
    private final Clock clock;
    private final int expiringWithinDays;

    public InventoryService(ProductRepository products, StockBatchRepository batches,
                            StockMovementRepository movements, AuditTrail audit, Clock clock,
                            @Value("${eurobake.inventory.expiring-within-days:3}") int expiringWithinDays) {
        this.products = products;
        this.batches = batches;
        this.movements = movements;
        this.audit = audit;
        this.clock = clock;
        this.expiringWithinDays = expiringWithinDays;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    @Transactional(readOnly = true)
    public List<ProductView> products(String query) {
        return products.stockOverview(pattern(query), today()).stream().map(InventoryService::view).toList();
    }

    @Transactional
    @CacheEvict(cacheNames = ALERTS_CACHE, allEntries = true)
    public ProductView create(ProductRequest request) {
        if (products.existsByNameIgnoreCase(request.name().trim())) {
            throw BusinessException.conflict("PRODUCT_EXISTS", "A product named " + request.name().trim() + " exists.");
        }
        Product product = products.save(new Product(request.name(), request.unitPrice(), request.criticalLevel(),
                clock.instant()));
        audit.record("Added product " + product.getName() + " at PHP " + product.getUnitPrice());
        return new ProductView(product.getId(), product.getName(), product.getUnitPrice(),
                product.getCriticalLevel(), 0, true);
    }

    @Transactional
    @CacheEvict(cacheNames = ALERTS_CACHE, allEntries = true)
    public ProductView update(long id, ProductRequest request) {
        Product product = activeProduct(id);
        if (products.existsByNameIgnoreCaseAndIdNot(request.name().trim(), id)) {
            throw BusinessException.conflict("PRODUCT_EXISTS", "Another product is named " + request.name().trim() + ".");
        }
        String before = product.getName() + " PHP " + product.getUnitPrice() + " min " + product.getCriticalLevel();
        product.update(request.name(), request.unitPrice(), request.criticalLevel(), clock.instant());
        audit.record("Updated product #" + id + ": " + before + " -> " + product.getName() + " PHP "
                + product.getUnitPrice() + " min " + product.getCriticalLevel());
        return products.stockOverview(pattern(product.getName()), today()).stream()
                .filter(row -> row.getId().equals(id)).findFirst().map(InventoryService::view)
                .orElseThrow();
    }

    /** Products are archived rather than deleted: past sales and the ledger still refer to them. */
    @Transactional
    @CacheEvict(cacheNames = ALERTS_CACHE, allEntries = true)
    public void archive(long id) {
        Product product = activeProduct(id);
        product.archive(clock.instant());
        audit.record("Archived product " + product.getName());
    }

    @Transactional(readOnly = true)
    public List<BatchView> batches(long productId) {
        LocalDate today = today();
        return batches.findInStockByProduct(productId).stream().map(b -> BatchView.of(b, today)).toList();
    }

    @Transactional(readOnly = true)
    public List<BatchView> sellable(String query, int limit) {
        LocalDate today = today();
        return batches.findSellable(pattern(query), today, Limit.of(Math.min(Math.max(limit, 1), 200)))
                .stream().map(b -> BatchView.of(b, today)).toList();
    }

    @Transactional
    @CacheEvict(cacheNames = ALERTS_CACHE, allEntries = true)
    public BatchView receive(long productId, ReceiveStockRequest request) {
        Product product = activeProduct(productId);
        LocalDate today = today();
        if (request.receivedOn().isAfter(today)) {
            throw BusinessException.badRequest("FUTURE_DELIVERY", "Stock cannot be received after today.");
        }
        if (!request.expiresOn().isAfter(today)) {
            throw BusinessException.badRequest("ALREADY_EXPIRED", "The expiry date must be after today.");
        }
        StockBatch batch = batches.lockBatch(productId, request.receivedOn(), request.expiresOn())
                .orElseGet(() -> batches.save(new StockBatch(product, request.receivedOn(), request.expiresOn())));
        batch.add(request.quantity());
        String actor = CurrentUser.current().username();
        movements.save(StockMovement.received(batch, request.quantity(), actor, request.note(), clock.instant()));
        audit.record("Received " + request.quantity() + " " + product.getName() + " (batch " + request.receivedOn()
                + ", expires " + request.expiresOn() + ")");
        return BatchView.of(batch, today);
    }

    @Transactional
    @CacheEvict(cacheNames = ALERTS_CACHE, allEntries = true)
    public BatchView remove(long batchId, RemoveStockRequest request) {
        List<StockBatch> locked = batches.lockAll(List.of(batchId));
        if (locked.isEmpty()) {
            throw BusinessException.notFound("Batch #" + batchId);
        }
        StockBatch batch = locked.getFirst();
        if (request.quantity() > batch.getQuantity()) {
            throw BusinessException.unprocessable("INSUFFICIENT_STOCK",
                    "Only " + batch.getQuantity() + " units are left in this batch.");
        }
        batch.take(request.quantity());
        movements.save(StockMovement.removed(batch, request.quantity(), CurrentUser.current().username(),
                request.reason(), clock.instant()));
        audit.record("Removed " + request.quantity() + " " + batch.getProduct().getName() + " from batch #"
                + batchId + ": " + request.reason());
        return BatchView.of(batch, today());
    }

    @Transactional(readOnly = true)
    @Cacheable(ALERTS_CACHE)
    public Alerts alerts() {
        LocalDate today = today();
        List<ProductView> low = products.stockOverview("%", today).stream()
                .map(InventoryService::view).filter(ProductView::lowStock).toList();
        List<BatchView> expiring = batches.findExpiringBetween(today, today.plusDays(expiringWithinDays))
                .stream().map(b -> BatchView.of(b, today)).toList();
        return new Alerts(low, expiring, expiringWithinDays);
    }

    /** Writes off every batch whose expiry date has arrived. Safe to run repeatedly and on many replicas. */
    @Transactional
    @CacheEvict(cacheNames = ALERTS_CACHE, allEntries = true)
    public SweepResult sweepExpired(String actor) {
        LocalDate today = today();
        Instant now = clock.instant();
        int units = 0;
        List<StockBatch> expired = batches.lockExpired(today);
        for (StockBatch batch : expired) {
            int removed = batch.clear();
            units += removed;
            movements.save(StockMovement.expired(batch, removed, null, actor,
                    "Expired on " + batch.getExpiresOn(), now));
        }
        if (!expired.isEmpty()) {
            audit.record(actor, "Wrote off " + units + " expired units from " + expired.size() + " batches");
        }
        return new SweepResult(expired.size(), units);
    }

    @Transactional(readOnly = true)
    public PageResponse<MovementView> movements(Long productId, StockMovement.Kind kind, int page, int size) {
        return PageResponse.of(movements.search(productId, kind,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200))), MovementView::of);
    }

    private Product activeProduct(long id) {
        return products.findById(id).filter(p -> p.getStatus() == Product.Status.ACTIVE)
                .orElseThrow(() -> BusinessException.notFound("Product #" + id));
    }

    private static String pattern(String query) {
        String text = query == null ? "" : query.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "").replace("%", "").replace("_", "");
        return "%" + text + "%";
    }

    private static ProductView view(ProductStockRow row) {
        int onHand = row.getOnHand() == null ? 0 : row.getOnHand().intValue();
        return new ProductView(row.getId(), row.getName(), row.getUnitPrice(), row.getCriticalLevel(), onHand,
                onHand <= row.getCriticalLevel());
    }
}
