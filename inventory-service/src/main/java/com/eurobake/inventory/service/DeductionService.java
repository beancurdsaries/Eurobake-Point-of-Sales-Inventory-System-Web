package com.eurobake.inventory.service;

import com.eurobake.common.audit.AuditTrail;
import com.eurobake.common.error.BusinessException;
import com.eurobake.common.security.CurrentUser;
import com.eurobake.inventory.api.InventoryDtos.DeductedLine;
import com.eurobake.inventory.api.InventoryDtos.DeductionLine;
import com.eurobake.inventory.api.InventoryDtos.DeductionRequest;
import com.eurobake.inventory.api.InventoryDtos.DeductionResult;
import com.eurobake.inventory.api.InventoryDtos.ReversalResult;
import com.eurobake.inventory.domain.Repositories.StockBatchRepository;
import com.eurobake.inventory.domain.Repositories.StockDeductionRepository;
import com.eurobake.inventory.domain.Repositories.StockMovementRepository;
import com.eurobake.inventory.domain.StockBatch;
import com.eurobake.inventory.domain.StockDeduction;
import com.eurobake.inventory.domain.StockMovement;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The inventory side of the checkout saga. {@link #apply} takes stock for a checkout exactly once
 * per request id and returns the authoritative prices; {@link #reverse} is its compensating action.
 */
@Service
public class DeductionService {

    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final StockDeductionRepository deductions;
    private final AuditTrail audit;
    private final Clock clock;

    public DeductionService(StockBatchRepository batches, StockMovementRepository movements,
                            StockDeductionRepository deductions, AuditTrail audit, Clock clock) {
        this.batches = batches;
        this.movements = movements;
        this.deductions = deductions;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    @CacheEvict(cacheNames = InventoryService.ALERTS_CACHE, allEntries = true)
    public DeductionResult apply(DeductionRequest request) {
        // Merge repeated batches and sort by id: every caller then locks rows in the same order.
        Map<Long, Integer> wanted = new TreeMap<>();
        for (DeductionLine line : request.lines()) {
            wanted.merge(line.batchId(), line.quantity(), Integer::sum);
        }
        List<StockBatch> locked = batches.lockAll(wanted.keySet());

        // Checked after locking, so a concurrent duplicate of this request waits and then replays.
        Optional<StockDeduction> previous = deductions.findByRequestId(request.requestId());
        if (previous.isPresent()) {
            if (previous.get().getStatus() == StockDeduction.Status.REVERSED) {
                throw BusinessException.conflict("REQUEST_REVERSED",
                        "Checkout " + request.requestId() + " was cancelled. Start a new checkout.");
            }
            return new DeductionResult(request.requestId(), replay(request.requestId()), true);
        }

        if (locked.size() != wanted.size()) {
            throw BusinessException.unprocessable("UNKNOWN_BATCH", "A batch in the cart no longer exists.");
        }
        LocalDate today = LocalDate.now(clock);
        Instant now = clock.instant();
        String actor = CurrentUser.current().username();
        for (StockBatch batch : locked) {
            int units = wanted.get(batch.getId());
            if (!batch.isSellableOn(today) || batch.getQuantity() < units) {
                throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                        "INSUFFICIENT_STOCK",
                        "Only " + (batch.isSellableOn(today) ? batch.getQuantity() : 0) + " "
                                + batch.getProduct().getName() + " (expires " + batch.getExpiresOn()
                                + ") can be sold.",
                        Map.of("batchId", batch.getId(), "available",
                                batch.isSellableOn(today) ? batch.getQuantity() : 0));
            }
        }
        for (StockBatch batch : locked) {
            int units = wanted.get(batch.getId());
            batch.take(units);
            movements.save(StockMovement.sold(batch, units, batch.getProduct().getUnitPrice(),
                    request.requestId(), actor, now));
        }
        deductions.save(StockDeduction.applied(request.requestId(), now));
        return new DeductionResult(request.requestId(), replay(request.requestId()), false);
    }

    @Transactional
    @CacheEvict(cacheNames = InventoryService.ALERTS_CACHE, allEntries = true)
    public ReversalResult reverse(String requestId, String reason) {
        Optional<StockDeduction> found = deductions.lockByRequestId(requestId);
        if (found.isEmpty()) {
            // Nothing was taken yet. Leave a tombstone so a delayed deduction cannot succeed later.
            deductions.save(StockDeduction.tombstone(requestId, clock.instant()));
            return new ReversalResult(requestId, 0, 0, false);
        }
        StockDeduction deduction = found.get();
        if (deduction.getStatus() == StockDeduction.Status.REVERSED) {
            return new ReversalResult(requestId, 0, 0, false);
        }
        List<StockMovement> sold = movements.findByReference(requestId, StockMovement.Kind.SOLD);
        batches.lockAll(sold.stream().map(m -> m.getBatch().getId()).toList());

        LocalDate today = LocalDate.now(clock);
        Instant now = clock.instant();
        String actor = CurrentUser.current().username();
        String note = reason == null || reason.isBlank() ? "Checkout reversed" : reason;
        int restocked = 0;
        int writtenOff = 0;
        for (StockMovement sale : sold) {
            StockBatch batch = sale.getBatch();
            int units = -sale.getQuantity();
            batch.add(units);
            movements.save(StockMovement.returned(batch, units, requestId, actor, note, now));
            if (batch.isExpiredOn(today)) {
                // Returned after its expiry date: book it back, then write it off, so the ledger balances.
                batch.take(units);
                movements.save(StockMovement.expired(batch, units, requestId, actor,
                        "Returned after expiry on " + batch.getExpiresOn(), now));
                writtenOff += units;
            } else {
                restocked += units;
            }
        }
        deduction.reverse(now);
        audit.record(actor, "Reversed checkout " + requestId + ": " + restocked + " units restocked, "
                + writtenOff + " written off (" + note + ")");
        return new ReversalResult(requestId, restocked, writtenOff, true);
    }

    private List<DeductedLine> replay(String requestId) {
        return movements.findByReference(requestId, StockMovement.Kind.SOLD).stream()
                .map(m -> new DeductedLine(m.getBatch().getId(), m.getProduct().getId(), m.getProduct().getName(),
                        m.getUnitPrice(), -m.getQuantity(), m.getBatch().getExpiresOn()))
                .toList();
    }
}
