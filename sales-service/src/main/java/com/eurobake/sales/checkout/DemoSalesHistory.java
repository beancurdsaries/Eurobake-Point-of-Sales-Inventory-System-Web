package com.eurobake.sales.checkout;

import com.eurobake.common.audit.AuditTrail;
import com.eurobake.sales.domain.OrderLine;
import com.eurobake.sales.domain.Payment;
import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.domain.SalesRepositories.SalesOrderRepository;
import com.eurobake.sales.payment.PaymentMethod;
import com.eurobake.sales.payment.PaymentProcessor.ChargeResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Random;

/**
 * Two weeks of imported sales for the demo dashboard. They are history only: no stock movements
 * exist for them in the inventory service, so refunding one restocks nothing.
 */
@Component
@Profile("demo")
class DemoSalesHistory implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSalesHistory.class);

    /** Product ids follow the inventory demo catalogue order. */
    private static final String[] NAMES = {"Pandesal", "Cheese Ensaymada", "Spanish Bread", "Ube Cheese Roll",
            "Butter Mamon", "Banana Loaf", "Chocolate Crinkles", "Coconut Macaroons", "Egg Pie Slice",
            "Whole Wheat Loaf", "Butter Cookies", "Cashew Tarts"};
    private static final int[] PRICES = {5, 35, 12, 25, 30, 145, 15, 18, 45, 95, 75, 40};

    private final SalesOrderRepository orders;
    private final AuditTrail audit;
    private final Clock clock;

    DemoSalesHistory(SalesOrderRepository orders, AuditTrail audit, Clock clock) {
        this.orders = orders;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (orders.count() > 0) {
            return;
        }
        Random random = new Random(2026);
        LocalDate today = LocalDate.now(clock);
        int created = 0;
        for (int daysAgo = 13; daysAgo >= 1; daysAgo--) {
            LocalDate day = today.minusDays(daysAgo);
            int count = 4 + random.nextInt(day.getDayOfWeek().getValue() >= 6 ? 7 : 4);
            for (int n = 0; n < count; n++) {
                ZonedDateTime at = day.atTime(6 + random.nextInt(13), random.nextInt(60)).atZone(clock.getZone());
                SalesOrder order = SalesOrder.pending("demo-" + day + "-" + n, 2L, "demo_cashier", at.toInstant());
                int lines = 1 + random.nextInt(3);
                for (int l = 0; l < lines; l++) {
                    int p = weightedProduct(random);
                    int qty = p == 0 ? 5 + random.nextInt(16) : 1 + random.nextInt(4);
                    order.addLine(new OrderLine((long) p + 1, NAMES[p], null, null, qty, BigDecimal.valueOf(PRICES[p])));
                }
                boolean card = random.nextInt(10) < 3;
                BigDecimal total = order.getTotal();
                BigDecimal tendered = card ? null : roundUp(total, random);
                order.paid(Payment.captured(new ChargeResult(card ? PaymentMethod.CARD : PaymentMethod.CASH, total,
                        tendered, card ? null : tendered.subtract(total), card ? "VISA" : null, card ? "4242" : null,
                        card ? String.format("%06d", random.nextInt(1_000_000)) : null,
                        (card ? "sim_ch_demo" : "cash-demo") + day + n), at.toInstant()), at.toInstant());
                order.backdate(at.toInstant());
                orders.save(order);
                created++;
            }
        }
        audit.record("system", "Demo: imported " + created + " historical orders");
        log.info("Demo profile: imported {} historical orders", created);
    }

    private static int weightedProduct(Random random) {
        int roll = random.nextInt(100);
        return roll < 25 ? 0 : roll < 35 ? 2 : roll < 45 ? 6 : 1 + random.nextInt(NAMES.length - 1);
    }

    /** Customers hand over round notes: the next 20, 50, 100 or 500 above the total. */
    private static BigDecimal roundUp(BigDecimal total, Random random) {
        int[] notes = {20, 50, 100, 500, 1000};
        int note = notes[random.nextInt(notes.length)];
        BigDecimal step = BigDecimal.valueOf(note);
        BigDecimal rounded = total.divide(step, 0, RoundingMode.CEILING).multiply(step);
        return rounded.setScale(2);
    }
}
