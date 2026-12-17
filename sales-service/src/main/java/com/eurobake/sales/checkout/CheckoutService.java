package com.eurobake.sales.checkout;

import com.eurobake.common.error.BusinessException;
import com.eurobake.common.security.CurrentUser;
import com.eurobake.sales.checkout.SalesDtos.CardInput;
import com.eurobake.sales.checkout.SalesDtos.CheckoutRequest;
import com.eurobake.sales.checkout.SalesDtos.OrderView;
import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.inventory.InventoryClient;
import com.eurobake.sales.inventory.InventoryClient.Deduction;
import com.eurobake.sales.inventory.InventoryClient.InventoryUnavailableException;
import com.eurobake.sales.payment.PaymentMethod;
import com.eurobake.sales.payment.PaymentProcessor;
import com.eurobake.sales.payment.PaymentProcessor.CardDetails;
import com.eurobake.sales.payment.PaymentProcessor.ChargeRequest;
import com.eurobake.sales.payment.PaymentProcessor.ChargeResult;
import com.eurobake.sales.payment.PaymentProcessorRegistry;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Orchestrates a checkout as a saga across two services:
 * <ol>
 *   <li>claim the request id locally (PENDING order: the idempotency key),</li>
 *   <li>take stock in the inventory service, which returns the authoritative prices,</li>
 *   <li>compare with the total the cashier saw,</li>
 *   <li>charge the tender through its {@link PaymentProcessor},</li>
 *   <li>record the PAID order.</li>
 * </ol>
 * Any failure after stock was taken runs the compensation (return the stock, refund the charge).
 * A compensation that cannot reach the inventory service is retried by {@link CompensationRetryJob}.
 */
@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    private final OrderRecorder recorder;
    private final InventoryClient inventory;
    private final PaymentProcessorRegistry processors;
    private final ObservationRegistry observations;
    private final MeterRegistry meters;

    public CheckoutService(OrderRecorder recorder, InventoryClient inventory, PaymentProcessorRegistry processors,
                           ObservationRegistry observations, MeterRegistry meters) {
        this.recorder = recorder;
        this.inventory = inventory;
        this.processors = processors;
        this.observations = observations;
        this.meters = meters;
    }

    /** @return the order, and whether it is a replay of an earlier identical request */
    public record Outcome(OrderView order, boolean replayed) {
    }

    public Outcome checkout(CheckoutRequest request, CurrentUser cashier) {
        PaymentMethod method = request.payment().method();
        return Observation.createNotStarted("eurobake.checkout", observations)
                .lowCardinalityKeyValue("method", method.name())
                .highCardinalityKeyValue("request.id", request.requestId())
                .observe(() -> {
                    try {
                        Outcome outcome = run(request, cashier);
                        count(outcome.replayed() ? "replayed" : "paid", method);
                        if (!outcome.replayed()) {
                            DistributionSummary.builder("eurobake.payment.amount").baseUnit("PHP")
                                    .tag("method", method.name()).register(meters)
                                    .record(outcome.order().total().doubleValue());
                        }
                        return outcome;
                    } catch (BusinessException failure) {
                        count(failure.getCode().toLowerCase(), method);
                        throw failure;
                    }
                });
    }

    private Outcome run(CheckoutRequest request, CurrentUser cashier) {
        OrderRecorder.Claim claim = recorder.claim(request.requestId(), cashier.id(), cashier.username());
        if (claim.existing().isPresent()) {
            return replay(claim.existing().get(), cashier);
        }
        Long orderId = claim.order().getId();
        PaymentProcessor processor = processors.forMethod(request.payment().method());

        Deduction deduction;
        try {
            deduction = inventory.deduct(request.requestId(), request.lines().stream()
                    .map(l -> new InventoryClient.Line(l.batchId(), l.quantity())).toList());
        } catch (InventoryUnavailableException unknown) {
            // The deduction may or may not have happened: compensate to be sure.
            compensate(orderId, request.requestId(), "Inventory unavailable during checkout");
            throw unknown;
        } catch (BusinessException rejected) {
            // Inventory refused in its own transaction, so nothing is held.
            recorder.failed(orderId, rejected.getMessage(), SalesOrder.StockState.NONE);
            throw rejected;
        }
        recorder.stockHeld(orderId);

        BigDecimal total = deduction.lines().stream()
                .map(l -> l.unitPrice().multiply(BigDecimal.valueOf(l.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        if (request.expectedTotal() != null && request.expectedTotal().compareTo(total) != 0) {
            compensate(orderId, request.requestId(), "Prices changed before payment");
            throw new BusinessException(HttpStatus.CONFLICT, "PRICE_CHANGED",
                    "Prices changed since the cart was built. The new total is PHP " + total
                            + ". Refresh the cart and take payment again.", Map.of("total", total));
        }

        ChargeResult charge;
        try {
            charge = processor.charge(new ChargeRequest(request.requestId(), total,
                    request.payment().cashTendered(), card(request.payment().card())));
        } catch (RuntimeException declined) {
            compensate(orderId, request.requestId(), "Payment not taken: " + declined.getMessage());
            throw declined;
        }

        try {
            return new Outcome(recorder.complete(orderId, deduction, charge), false);
        } catch (RuntimeException failure) {
            log.error("Could not record paid order {}; refunding and returning stock", request.requestId(), failure);
            processor.refund(charge.providerReference(), charge.amount());
            compensate(orderId, request.requestId(), "Order could not be saved");
            throw failure;
        }
    }

    private Outcome replay(SalesOrder previous, CurrentUser cashier) {
        if (!previous.getCashierUsername().equals(cashier.username())) {
            throw BusinessException.conflict("REQUEST_ID_IN_USE", "This request id belongs to another register.");
        }
        return switch (previous.getStatus()) {
            case PAID, REFUNDED -> new Outcome(recorder.view(previous.getId()), true);
            case PENDING -> throw BusinessException.conflict("CHECKOUT_IN_PROGRESS",
                    "This checkout is still being processed. Wait a moment and look it up in Orders.");
            case FAILED -> throw BusinessException.conflict("CHECKOUT_FAILED",
                    "This checkout already failed: " + previous.getFailureReason() + " Start a new checkout.");
        };
    }

    /** Returns held stock. If inventory cannot be reached, the order is flagged for the retry job. */
    void compensate(Long orderId, String requestId, String reason) {
        SalesOrder.StockState stock;
        try {
            inventory.reverse(requestId, reason);
            stock = SalesOrder.StockState.RELEASED;
        } catch (RuntimeException unreachable) {
            log.error("Stock release for checkout {} failed; it will be retried", requestId, unreachable);
            stock = SalesOrder.StockState.RELEASE_PENDING;
        }
        recorder.failed(orderId, reason, stock);
    }

    private static CardDetails card(CardInput card) {
        return card == null ? null
                : new CardDetails(card.number(), card.expMonth(), card.expYear(), card.cvc(), card.holderName());
    }

    private void count(String outcome, PaymentMethod method) {
        meters.counter("eurobake.checkout.outcomes", "outcome", outcome, "method", method.name()).increment();
    }
}
