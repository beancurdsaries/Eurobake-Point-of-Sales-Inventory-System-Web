package com.eurobake.inventory;

import com.eurobake.common.test.DatabaseVendors;
import com.eurobake.inventory.api.InventoryDtos.BatchView;
import com.eurobake.inventory.api.InventoryDtos.DeductionLine;
import com.eurobake.inventory.api.InventoryDtos.DeductionRequest;
import com.eurobake.inventory.api.InventoryDtos.ProductRequest;
import com.eurobake.inventory.api.InventoryDtos.ProductView;
import com.eurobake.inventory.api.InventoryDtos.ReceiveStockRequest;
import com.eurobake.inventory.domain.StockMovement;
import com.eurobake.inventory.service.DeductionService;
import com.eurobake.inventory.service.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Migrations, aggregate queries, pessimistic locks and the ledger on a real database. */
@SpringBootTest
@ActiveProfiles(resolver = DatabaseVendors.Profile.class)
@Import(DatabaseVendors.Container.class)
class DatabaseVendorIT {

    @Autowired
    InventoryService inventory;

    @Autowired
    DeductionService deductions;

    @Test
    void stockLifecycleWorksOnThisVendor() {
        LocalDate today = inventory.today();
        ProductView product = inventory.create(new ProductRequest("Pandesal", new BigDecimal("5.00"), 30));
        BatchView soon = inventory.receive(product.id(), new ReceiveStockRequest(today, today.plusDays(1), 10, null));
        inventory.receive(product.id(), new ReceiveStockRequest(today.minusDays(1), today.plusDays(3), 20, "Delivery"));

        assertThat(inventory.products("pan")).singleElement()
                .satisfies(p -> {
                    assertThat(p.onHand()).isEqualTo(30);
                    assertThat(p.lowStock()).isTrue();
                });
        assertThat(inventory.sellable("pan", 10)).first().extracting(BatchView::id).isEqualTo(soon.id());

        var deducted = deductions.apply(new DeductionRequest("vendor-it-0001", List.of(new DeductionLine(soon.id(), 4))));
        assertThat(deducted.lines()).singleElement().extracting(l -> l.unitPrice()).isEqualTo(new BigDecimal("5.00"));
        assertThat(deductions.apply(new DeductionRequest("vendor-it-0001",
                List.of(new DeductionLine(soon.id(), 4)))).replayed()).isTrue();
        assertThat(deductions.reverse("vendor-it-0001", "test").unitsRestocked()).isEqualTo(4);

        assertThat(inventory.alerts().expiringSoon()).isNotEmpty();
        assertThat(inventory.movements(null, null, 0, 50).totalElements()).isEqualTo(4);
        assertThat(inventory.movements(product.id(), StockMovement.Kind.SOLD, 0, 50).content()).hasSize(1);
        assertThat(inventory.sweepExpired("test").batches()).isZero();
    }
}
