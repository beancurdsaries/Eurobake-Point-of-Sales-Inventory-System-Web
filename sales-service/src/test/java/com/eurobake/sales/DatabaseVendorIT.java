package com.eurobake.sales;

import com.eurobake.common.security.CurrentUser;
import com.eurobake.common.test.DatabaseVendors;
import com.eurobake.sales.checkout.CheckoutService;
import com.eurobake.sales.checkout.OrderService;
import com.eurobake.sales.checkout.ReportService;
import com.eurobake.sales.checkout.SalesDtos.CartLine;
import com.eurobake.sales.checkout.SalesDtos.CheckoutRequest;
import com.eurobake.sales.checkout.SalesDtos.OrderView;
import com.eurobake.sales.checkout.SalesDtos.PaymentInput;
import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.inventory.InventoryClient;
import com.eurobake.sales.inventory.InventoryClient.DeductedLine;
import com.eurobake.sales.inventory.InventoryClient.Deduction;
import com.eurobake.sales.inventory.InventoryClient.Reversal;
import com.eurobake.sales.payment.PaymentMethod;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Order, payment and reporting persistence on a real database. */
@SpringBootTest
@ActiveProfiles(resolver = DatabaseVendors.Profile.class)
@Import(DatabaseVendors.Container.class)
class DatabaseVendorIT {

    @Autowired
    CheckoutService checkout;

    @Autowired
    OrderService orders;

    @Autowired
    ReportService reports;

    @Autowired
    Clock clock;

    @MockitoBean
    InventoryClient inventory;

    @Test
    void checkoutRefundAndReportsWorkOnThisVendor() {
        when(inventory.deduct(anyString(), anyList())).thenAnswer(call -> new Deduction(call.getArgument(0),
                List.of(new DeductedLine(7L, 1L, "Pandesal", new BigDecimal("5.00"), 3, LocalDate.now(clock).plusDays(1)),
                        new DeductedLine(9L, 6L, "Banana Loaf", new BigDecimal("145.00"), 2, LocalDate.now(clock).plusDays(4))),
                false));
        when(inventory.reverse(anyString(), anyString())).thenReturn(new Reversal("x", 5, 0, true));
        CurrentUser cashier = new CurrentUser(2L, "demo_cashier", List.of("STAFF"));
        CurrentUser admin = new CurrentUser(1L, "owner", List.of("ADMIN"));

        OrderView paid = checkout.checkout(new CheckoutRequest("vendor-it-0001",
                List.of(new CartLine(7L, 3), new CartLine(9L, 2)), new BigDecimal("305.00"),
                new PaymentInput(PaymentMethod.CASH, new BigDecimal("500.00"), null)), cashier).order();
        assertThat(paid.payment().change()).isEqualByComparingTo("195.00");
        assertThat(checkout.checkout(new CheckoutRequest("vendor-it-0001", List.of(new CartLine(7L, 3)), null,
                new PaymentInput(PaymentMethod.CASH, new BigDecimal("500.00"), null)), cashier).replayed()).isTrue();

        LocalDate today = LocalDate.now(clock);
        ReportService.Summary summary = reports.summary(today, today);
        assertThat(summary.orders()).isEqualTo(1);
        assertThat(summary.revenue()).isEqualByComparingTo("305.00");
        assertThat(summary.topProducts()).extracting(ReportService.ProductTotal::productName)
                .containsExactly("Banana Loaf", "Pandesal");

        assertThat(orders.refund(paid.id(), "Customer changed their mind", admin).status())
                .isEqualTo(SalesOrder.Status.REFUNDED);
        assertThat(orders.search(today, today, null, null, 0, 10, admin).content()).singleElement()
                .satisfies(o -> assertThat(o.status()).isEqualTo(SalesOrder.Status.REFUNDED));
        assertThat(reports.summary(today.minusDays(1), today).refunds()).isEqualTo(1);
    }
}
