package com.eurobake.sales.checkout;

import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.domain.SalesRepositories.SalesOrderRepository;
import com.eurobake.sales.inventory.InventoryClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Finishes compensations that failed because the inventory service was unreachable. The reversal
 * endpoint is idempotent, so retrying on every replica is harmless.
 */
@Component
class CompensationRetryJob {

    private static final Logger log = LoggerFactory.getLogger(CompensationRetryJob.class);

    private final SalesOrderRepository orders;
    private final InventoryClient inventory;
    private final OrderRecorder recorder;

    CompensationRetryJob(SalesOrderRepository orders, InventoryClient inventory, OrderRecorder recorder) {
        this.orders = orders;
        this.inventory = inventory;
        this.recorder = recorder;
    }

    @Scheduled(fixedDelayString = "${eurobake.sales.compensation-retry-delay:60s}",
            initialDelayString = "${eurobake.sales.compensation-retry-delay:60s}")
    void retryPendingReleases() {
        for (SalesOrder order : orders.findByStockState(SalesOrder.StockState.RELEASE_PENDING, Limit.of(50))) {
            try {
                inventory.reverse(order.getRequestId(), "Retried stock release for a failed checkout");
                recorder.stockReleased(order.getId());
                log.info("Released stock held by failed checkout {}", order.getRequestId());
            } catch (RuntimeException stillDown) {
                log.warn("Stock release for {} still failing: {}", order.getRequestId(), stillDown.getMessage());
                return;
            }
        }
    }
}
