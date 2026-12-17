package com.eurobake.sales.payment;

import java.math.BigDecimal;

/**
 * Port to an external card acquirer. {@link SimulatedCardGateway} is the built-in adapter; a real
 * provider (Stripe, Adyen, PayMongo) would be another adapter behind the same interface.
 */
public interface CardGateway {

    /** Authorizes and captures in one step. Same idempotency key, same result, one charge. */
    Approval sale(String idempotencyKey, BigDecimal amount, String currency, PaymentProcessor.CardDetails card);

    String refund(String chargeReference, BigDecimal amount);

    record Approval(String chargeReference, String authCode) {
    }

    /** The acquirer could not be reached or failed; the charge outcome is unknown. */
    class GatewayUnavailableException extends RuntimeException {
        public GatewayUnavailableException(String message) {
            super(message);
        }
    }
}
