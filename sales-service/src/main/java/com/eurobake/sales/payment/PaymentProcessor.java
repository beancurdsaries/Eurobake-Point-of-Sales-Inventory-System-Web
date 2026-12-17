package com.eurobake.sales.payment;

import java.math.BigDecimal;

/**
 * Strategy for taking one kind of payment. Adding GCash or another tender means one more
 * implementation; {@link PaymentProcessorRegistry} picks it up and checkout does not change.
 */
public interface PaymentProcessor {

    PaymentMethod method();

    /**
     * Takes the full amount or throws {@link PaymentDeclinedException}. Implementations must be
     * idempotent on {@link ChargeRequest#idempotencyKey()}.
     */
    ChargeResult charge(ChargeRequest request);

    /** Returns the full amount of a previous charge. Idempotent: refunding twice changes nothing. */
    RefundResult refund(String providerReference, BigDecimal amount);

    record CardDetails(String number, int expMonth, int expYear, String cvc, String holderName) {
        /** Never print the card number or security code, even in debug logs. */
        @Override
        public String toString() {
            return "CardDetails[****" + CardNumbers.lastFour(number) + "]";
        }
    }

    record ChargeRequest(String idempotencyKey, BigDecimal amount, BigDecimal cashTendered, CardDetails card) {
    }

    record ChargeResult(PaymentMethod method, BigDecimal amount, BigDecimal tendered, BigDecimal change,
                        String cardBrand, String cardLast4, String authCode, String providerReference) {
    }

    record RefundResult(String refundReference) {
    }
}
