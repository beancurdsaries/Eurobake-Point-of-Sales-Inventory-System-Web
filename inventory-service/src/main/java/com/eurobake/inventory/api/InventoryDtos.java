package com.eurobake.inventory.api;

import com.eurobake.inventory.domain.StockBatch;
import com.eurobake.inventory.domain.StockMovement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Request and response contracts of the inventory API. */
public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record ProductRequest(
            @NotBlank @Size(max = 160) String name,
            @NotNull @DecimalMin(value = "0.01", message = "Enter a price above zero.")
            @Digits(integer = 10, fraction = 2, message = "Use at most two decimal places.") BigDecimal unitPrice,
            @Min(0) @Max(100000) int criticalLevel) {
    }

    public record ProductView(Long id, String name, BigDecimal unitPrice, int criticalLevel, int onHand,
                              boolean lowStock) {
    }

    public record BatchView(Long id, Long productId, String productName, BigDecimal unitPrice,
                            LocalDate receivedOn, LocalDate expiresOn, int quantity, long daysLeft) {
        public static BatchView of(StockBatch b, LocalDate today) {
            return new BatchView(b.getId(), b.getProduct().getId(), b.getProduct().getName(),
                    b.getProduct().getUnitPrice(), b.getReceivedOn(), b.getExpiresOn(), b.getQuantity(),
                    ChronoUnit.DAYS.between(today, b.getExpiresOn()));
        }
    }

    public record ReceiveStockRequest(@NotNull LocalDate receivedOn, @NotNull LocalDate expiresOn,
                                      @Min(1) @Max(100000) int quantity, @Size(max = 255) String note) {
    }

    public record RemoveStockRequest(@Min(1) @Max(100000) int quantity, @NotBlank @Size(max = 255) String reason) {
    }

    public record Alerts(List<ProductView> lowStock, List<BatchView> expiringSoon, int expiringWithinDays) {
    }

    public record SweepResult(int batches, int units) {
    }

    public record MovementView(Long id, Long productId, String productName, Long batchId, LocalDate expiresOn,
                               StockMovement.Kind kind, int quantity, BigDecimal unitPrice, String reference,
                               String actor, String note, Instant createdAt) {
        public static MovementView of(StockMovement m) {
            return new MovementView(m.getId(), m.getProduct().getId(), m.getProduct().getName(),
                    m.getBatch().getId(), m.getBatch().getExpiresOn(), m.getKind(), m.getQuantity(),
                    m.getUnitPrice(), m.getReference(), m.getActor(), m.getNote(), m.getCreatedAt());
        }
    }

    // ---- Internal contract used by the sales service ----

    public record DeductionLine(@NotNull Long batchId, @Min(1) @Max(10000) int quantity) {
    }

    public record DeductionRequest(@NotBlank @Size(max = 64) String requestId,
                                   @NotEmpty @Size(max = 100) List<@Valid DeductionLine> lines) {
    }

    public record DeductedLine(Long batchId, Long productId, String productName, BigDecimal unitPrice,
                               int quantity, LocalDate expiresOn) {
    }

    public record DeductionResult(String requestId, List<DeductedLine> lines, boolean replayed) {
    }

    public record ReversalRequest(@Size(max = 255) String reason) {
    }

    public record ReversalResult(String requestId, int unitsRestocked, int unitsWrittenOff, boolean wasApplied) {
    }
}
