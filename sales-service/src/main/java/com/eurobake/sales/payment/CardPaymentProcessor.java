package com.eurobake.sales.payment;

import com.eurobake.common.error.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;

/** Card payments: validates locally, then authorizes and captures through the {@link CardGateway}. */
@Component
public class CardPaymentProcessor implements PaymentProcessor {

    private final CardGateway gateway;
    private final Clock clock;

    public CardPaymentProcessor(CardGateway gateway, Clock clock) {
        this.gateway = gateway;
        this.clock = clock;
    }

    @Override
    public PaymentMethod method() {
        return PaymentMethod.CARD;
    }

    @Override
    public ChargeResult charge(ChargeRequest request) {
        CardDetails card = request.card();
        if (card == null) {
            throw BusinessException.badRequest("CARD_REQUIRED", "Enter the card details.");
        }
        if (!CardNumbers.passesLuhn(card.number())) {
            throw new PaymentDeclinedException("invalid_number", "The card number is not valid.");
        }
        if (card.cvc() == null || !card.cvc().matches("\\d{3,4}")) {
            throw new PaymentDeclinedException("invalid_cvc", "The security code is not valid.");
        }
        YearMonth expiry;
        try {
            expiry = YearMonth.of(card.expYear(), card.expMonth());
        } catch (RuntimeException invalid) {
            throw new PaymentDeclinedException("invalid_expiry", "The expiry date is not valid.");
        }
        if (expiry.isBefore(YearMonth.now(clock))) {
            throw new PaymentDeclinedException("expired_card", "The card has expired.");
        }
        CardGateway.Approval approval;
        try {
            approval = gateway.sale(request.idempotencyKey(), request.amount(), "PHP", card);
        } catch (CardGateway.GatewayUnavailableException outage) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "GATEWAY_UNAVAILABLE",
                    "The card network is not responding. Try again or take cash.");
        }
        return new ChargeResult(PaymentMethod.CARD, request.amount(), null, null,
                CardNumbers.brand(card.number()), CardNumbers.lastFour(card.number()),
                approval.authCode(), approval.chargeReference());
    }

    @Override
    public RefundResult refund(String providerReference, BigDecimal amount) {
        return new RefundResult(gateway.refund(providerReference, amount));
    }
}
