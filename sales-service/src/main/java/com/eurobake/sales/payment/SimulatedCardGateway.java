package com.eurobake.sales.payment;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An in-process acquirer for demos and tests. No card data leaves the service and no money moves.
 * It honours the usual test numbers:
 * <ul>
 *   <li>{@code 4242 4242 4242 4242}, {@code 5555 5555 5555 4444}: approved</li>
 *   <li>{@code 4000 0000 0000 0002}: declined, {@code card_declined}</li>
 *   <li>{@code 4000 0000 0000 9995}: declined, {@code insufficient_funds}</li>
 *   <li>{@code 4000 0000 0000 0119}: acquirer unavailable (outcome unknown)</li>
 * </ul>
 * Any other number that passes the Luhn check is approved.
 */
@Component
public class SimulatedCardGateway implements CardGateway {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, Approval> byIdempotencyKey = new ConcurrentHashMap<>();
    private final Map<String, String> refunds = new ConcurrentHashMap<>();

    @Override
    public Approval sale(String idempotencyKey, BigDecimal amount, String currency, PaymentProcessor.CardDetails card) {
        Approval previous = byIdempotencyKey.get(idempotencyKey);
        if (previous != null) {
            return previous;
        }
        switch (CardNumbers.digits(card.number())) {
            case "4000000000000002" -> throw new PaymentDeclinedException("card_declined", "The card was declined.");
            case "4000000000009995" -> throw new PaymentDeclinedException("insufficient_funds",
                    "The card has insufficient funds.");
            case "4000000000000119" -> throw new GatewayUnavailableException("Simulated acquirer outage");
            default -> {
            }
        }
        Approval approval = new Approval("sim_ch_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20),
                String.format("%06d", RANDOM.nextInt(1_000_000)));
        Approval raced = byIdempotencyKey.putIfAbsent(idempotencyKey, approval);
        return raced == null ? approval : raced;
    }

    @Override
    public String refund(String chargeReference, BigDecimal amount) {
        return refunds.computeIfAbsent(chargeReference,
                ref -> "sim_re_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
    }
}
