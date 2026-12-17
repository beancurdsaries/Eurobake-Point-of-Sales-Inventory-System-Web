package com.eurobake.inventory.api;

import com.eurobake.inventory.api.InventoryDtos.DeductionRequest;
import com.eurobake.inventory.api.InventoryDtos.DeductionResult;
import com.eurobake.inventory.api.InventoryDtos.ReversalRequest;
import com.eurobake.inventory.api.InventoryDtos.ReversalResult;
import com.eurobake.inventory.service.DeductionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service API for the checkout saga. Needs a client-credentials token with the
 * {@code inventory.write} scope; employee tokens are refused, and the gateway does not route it.
 */
@RestController
@RequestMapping("/internal/deductions")
@PreAuthorize("hasAuthority('SCOPE_inventory.write')")
@Tag(name = "Internal: checkout saga")
public class InternalDeductionController {

    private final DeductionService deductions;

    public InternalDeductionController(DeductionService deductions) {
        this.deductions = deductions;
    }

    @PostMapping
    @Operation(summary = "Take stock for a checkout. Idempotent on requestId.")
    public ResponseEntity<DeductionResult> deduct(@Valid @RequestBody DeductionRequest request) {
        DeductionResult result = deductions.apply(request);
        return ResponseEntity.status(result.replayed() ? 200 : 201)
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(result);
    }

    @PostMapping("/{requestId}/reversal")
    @Operation(summary = "Compensate a checkout: return its stock. Idempotent, and safe before the deduction.")
    public ReversalResult reverse(@PathVariable String requestId,
                                  @Valid @RequestBody(required = false) ReversalRequest request) {
        return deductions.reverse(requestId, request == null ? null : request.reason());
    }
}
