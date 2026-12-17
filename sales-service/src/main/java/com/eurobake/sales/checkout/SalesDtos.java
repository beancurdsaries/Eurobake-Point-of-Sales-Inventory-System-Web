package com.eurobake.sales.checkout;

import com.eurobake.sales.domain.OrderLine;
import com.eurobake.sales.domain.Payment;
import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.payment.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class SalesDtos {

    private SalesDtos() {
    }

    public record CartLine(@NotNull Long batchId, @Min(1) @Max(10000) int quantity) {
    }

    public record CardInput(
            @NotBlank @Pattern(regexp = "[0-9 \\-]{12,23}", message = "Enter the card number.") String number,
            @Min(1) @Max(12) int expMonth,
            @Min(2000) @Max(2100) int expYear,
            @NotBlank @Pattern(regexp = "\\d{3,4}", message = "Enter the 3 or 4 digit code.") String cvc,
            @Size(max = 64) String holderName) {
        @Override
        public String toString() {
            return "CardInput[masked]";
        }
    }

    public record PaymentInput(@NotNull PaymentMethod method, BigDecimal cashTendered, @Valid CardInput card) {
    }

    /**
     * @param requestId     idempotency key chosen by the register; retrying with the same key never sells twice
     * @param expectedTotal the total the cashier saw; if prices changed meanwhile the sale stops before payment
     */
    public record CheckoutRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9-]{8,64}", message = "Use 8 to 64 letters, digits or dashes.")
            String requestId,
            @NotEmpty @Size(max = 100) List<@Valid CartLine> lines,
            BigDecimal expectedTotal,
            @NotNull @Valid PaymentInput payment) {
    }

    public record RefundRequest(@NotBlank @Size(max = 255) String reason) {
    }

    public record LineView(Long productId, String productName, Long batchId, LocalDate expiresOn, int quantity,
                           BigDecimal unitPrice, BigDecimal lineTotal) {
        static LineView of(OrderLine l) {
            return new LineView(l.getProductId(), l.getProductName(), l.getBatchId(), l.getExpiresOn(),
                    l.getQuantity(), l.getUnitPrice(), l.getLineTotal());
        }
    }

    public record PaymentView(PaymentMethod method, Payment.Status status, BigDecimal amount, BigDecimal tendered,
                              BigDecimal change, String cardBrand, String cardLast4, String authCode,
                              String reference) {
        static PaymentView of(Payment p) {
            return p == null ? null : new PaymentView(p.getMethod(), p.getStatus(), p.getAmount(), p.getTendered(),
                    p.getChangeDue(), p.getCardBrand(), p.getCardLast4(), p.getAuthCode(), p.getProviderReference());
        }
    }

    /** A full order, as printed on the receipt. */
    public record OrderView(Long id, String requestId, SalesOrder.Status status, String cashier, Instant createdAt,
                            int itemCount, BigDecimal total, List<LineView> lines, PaymentView payment,
                            Instant refundedAt, String refundedBy, String refundReason, String failureReason) {
        public static OrderView of(SalesOrder o) {
            return new OrderView(o.getId(), o.getRequestId(), o.getStatus(), o.getCashierUsername(), o.getCreatedAt(),
                    o.getItemCount(), o.getTotal(), o.getLines().stream().map(LineView::of).toList(),
                    PaymentView.of(o.getPayment()), o.getRefundedAt(), o.getRefundedBy(), o.getRefundReason(),
                    o.getFailureReason());
        }
    }

    public record OrderSummary(Long id, Instant createdAt, String cashier, SalesOrder.Status status, int itemCount,
                               BigDecimal total, PaymentMethod method) {
        public static OrderSummary of(SalesOrder o) {
            return new OrderSummary(o.getId(), o.getCreatedAt(), o.getCashierUsername(), o.getStatus(),
                    o.getItemCount(), o.getTotal(), o.getPayment() == null ? null : o.getPayment().getMethod());
        }
    }
}
