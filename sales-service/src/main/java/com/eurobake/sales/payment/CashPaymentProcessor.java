package com.eurobake.sales.payment;

import com.eurobake.common.error.BusinessException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/** Cash at the counter: the tender must cover the total, and the change is computed here, not in the browser. */
@Component
public class CashPaymentProcessor implements PaymentProcessor {

    private static final BigDecimal LIMIT = new BigDecimal("1000000.00");

    @Override
    public PaymentMethod method() {
        return PaymentMethod.CASH;
    }

    @Override
    public ChargeResult charge(ChargeRequest request) {
        BigDecimal tendered = request.cashTendered();
        if (tendered == null || tendered.signum() <= 0 || tendered.scale() > 2 || tendered.compareTo(LIMIT) > 0) {
            throw BusinessException.badRequest("INVALID_CASH", "Enter cash received as a positive amount in pesos and centavos.");
        }
        BigDecimal amount = request.amount();
        if (tendered.compareTo(amount) < 0) {
            throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_CASH",
                    "Cash received is less than the amount due of PHP " + amount + ".", Map.of("amountDue", amount));
        }
        return new ChargeResult(PaymentMethod.CASH, amount, tendered.setScale(2),
                tendered.subtract(amount).setScale(2), null, null, null, "cash-" + request.idempotencyKey());
    }

    @Override
    public RefundResult refund(String providerReference, BigDecimal amount) {
        return new RefundResult("cash-refund-" + providerReference);
    }
}
