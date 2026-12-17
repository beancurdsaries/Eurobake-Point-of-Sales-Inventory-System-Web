package com.eurobake.inventory.service;

import com.eurobake.common.security.CurrentUser;
import com.eurobake.inventory.api.InventoryDtos.SweepResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Writes off expired stock just after midnight in the bakery's time zone, and once at start-up. */
@Component
class ExpirySweepScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpirySweepScheduler.class);

    private final InventoryService inventory;

    ExpirySweepScheduler(InventoryService inventory) {
        this.inventory = inventory;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "${eurobake.inventory.expiry-sweep-cron:0 5 0 * * *}", zone = "${eurobake.zone:Asia/Manila}")
    void sweep() {
        SweepResult result = inventory.sweepExpired(CurrentUser.SYSTEM);
        log.info("Expiry sweep wrote off {} units from {} batches", result.units(), result.batches());
    }
}
