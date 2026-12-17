package com.eurobake.sales.api;

import com.eurobake.common.security.CurrentUser;
import com.eurobake.common.web.PageResponse;
import com.eurobake.sales.checkout.CheckoutService;
import com.eurobake.sales.checkout.CheckoutService.Outcome;
import com.eurobake.sales.checkout.OrderService;
import com.eurobake.sales.checkout.ReportService;
import com.eurobake.sales.checkout.ReportService.ProductTotal;
import com.eurobake.sales.checkout.ReportService.Summary;
import com.eurobake.sales.checkout.SalesDtos.CheckoutRequest;
import com.eurobake.sales.checkout.SalesDtos.OrderSummary;
import com.eurobake.sales.checkout.SalesDtos.OrderView;
import com.eurobake.sales.checkout.SalesDtos.RefundRequest;
import com.eurobake.sales.domain.SalesOrder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/sales")
@Tag(name = "Sales")
public class SalesController {

    private final CheckoutService checkout;
    private final OrderService orders;
    private final ReportService reports;

    public SalesController(CheckoutService checkout, OrderService orders, ReportService reports) {
        this.checkout = checkout;
        this.orders = orders;
        this.reports = reports;
    }

    @PostMapping("/checkout")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    @Operation(summary = "Sell a cart: take stock, charge the tender, record the order",
            description = "Idempotent on requestId: resending the same request returns the original order "
                    + "with Idempotent-Replayed: true and never charges or takes stock twice.")
    public ResponseEntity<OrderView> checkout(@Valid @RequestBody CheckoutRequest request, Authentication auth) {
        Outcome outcome = checkout.checkout(request, CurrentUser.from(auth));
        ResponseEntity.BodyBuilder response = outcome.replayed() ? ResponseEntity.ok()
                : ResponseEntity.created(URI.create("/api/sales/orders/" + outcome.order().id()));
        return response
                .header("Idempotent-Replayed", String.valueOf(outcome.replayed()))
                .body(outcome.order());
    }

    @GetMapping("/orders")
    @Operation(summary = "Orders in a date range, newest first. Cashiers see only their own.")
    public PageResponse<OrderSummary> orders(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) SalesOrder.Status status,
            @RequestParam(required = false) String cashier,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            Authentication auth) {
        return orders.search(from, to, status, cashier, page, size, CurrentUser.from(auth));
    }

    @GetMapping("/orders/{id}")
    @Operation(summary = "One order with its lines and payment, for the receipt")
    public OrderView order(@PathVariable long id, Authentication auth) {
        return orders.find(id, CurrentUser.from(auth));
    }

    @PostMapping("/orders/{id}/refund")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Refund a paid order: restock, refund the tender, mark it refunded")
    public OrderView refund(@PathVariable long id, @Valid @RequestBody RefundRequest request, Authentication auth) {
        return orders.refund(id, request.reason(), CurrentUser.from(auth));
    }

    @GetMapping("/reports/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public Summary summary(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.summary(from, to);
    }

    @GetMapping("/reports/products")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ProductTotal> productsSold(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.productsSold(from, to);
    }
}
