package com.eurobake.inventory.api;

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
import com.eurobake.inventory.domain.StockMovement;
import com.eurobake.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
@Tag(name = "Inventory")
public class InventoryController {

    private final InventoryService inventory;

    public InventoryController(InventoryService inventory) {
        this.inventory = inventory;
    }

    @GetMapping("/products")
    @Operation(summary = "Active products with stock that can be sold today")
    public List<ProductView> products(@RequestParam(required = false) String q) {
        return inventory.products(q);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ProductView create(@Valid @RequestBody ProductRequest request) {
        return inventory.create(request);
    }

    @PutMapping("/products/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductView update(@PathVariable long id, @Valid @RequestBody ProductRequest request) {
        return inventory.update(id, request);
    }

    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Archive a product. Sales history keeps referring to it.")
    public void archive(@PathVariable long id) {
        inventory.archive(id);
    }

    @GetMapping("/products/{id}/batches")
    public List<BatchView> batches(@PathVariable long id) {
        return inventory.batches(id);
    }

    @PostMapping("/products/{id}/batches")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Receive stock into a batch (merged with an existing batch of the same dates)")
    public BatchView receive(@PathVariable long id, @Valid @RequestBody ReceiveStockRequest request) {
        return inventory.receive(id, request);
    }

    @GetMapping("/batches/sellable")
    @Operation(summary = "Batches the register can sell today, soonest expiry first")
    public List<BatchView> sellable(@RequestParam(required = false) String q,
                                    @RequestParam(defaultValue = "100") int limit) {
        return inventory.sellable(q, limit);
    }

    @PostMapping("/batches/{id}/removals")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Remove damaged or miscounted units from a batch")
    public BatchView remove(@PathVariable long id, @Valid @RequestBody RemoveStockRequest request) {
        return inventory.remove(id, request);
    }

    @GetMapping("/alerts")
    @Operation(summary = "Low stock and batches expiring soon")
    public Alerts alerts() {
        return inventory.alerts();
    }

    @PostMapping("/expiry-sweep")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Write off expired batches now instead of waiting for the nightly run")
    public SweepResult sweep() {
        return inventory.sweepExpired(CurrentUser.current().username());
    }

    @GetMapping("/movements")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Stock ledger, newest first")
    public PageResponse<MovementView> movements(@RequestParam(required = false) Long productId,
                                                @RequestParam(required = false) StockMovement.Kind kind,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        return inventory.movements(productId, kind, page, size);
    }
}
