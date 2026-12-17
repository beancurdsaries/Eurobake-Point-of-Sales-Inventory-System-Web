package com.eurobake.sales;

import com.eurobake.common.error.BusinessException;
import com.eurobake.sales.domain.SalesOrder;
import com.eurobake.sales.domain.SalesRepositories.SalesOrderRepository;
import com.eurobake.sales.inventory.InventoryClient;
import com.eurobake.sales.inventory.InventoryClient.DeductedLine;
import com.eurobake.sales.inventory.InventoryClient.Deduction;
import com.eurobake.sales.inventory.InventoryClient.InventoryUnavailableException;
import com.eurobake.sales.inventory.InventoryClient.Reversal;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class CheckoutSagaTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    SalesOrderRepository orders;

    @MockitoBean
    InventoryClient inventory;

    @BeforeEach
    void stockIsAvailable() {
        // 3 Pandesal at 5.00 and 2 Banana Loaf at 145.00: PHP 305.00, as in the desktop test script.
        when(inventory.deduct(anyString(), anyList())).thenAnswer(call -> new Deduction(call.getArgument(0), List.of(
                new DeductedLine(11L, 1L, "Pandesal", new BigDecimal("5.00"), 3, LocalDate.now().plusDays(1)),
                new DeductedLine(16L, 6L, "Banana Loaf", new BigDecimal("145.00"), 2, LocalDate.now().plusDays(4))),
                false));
        when(inventory.reverse(anyString(), anyString())).thenAnswer(call ->
                new Reversal(call.getArgument(0), 5, 0, true));
    }

    @Test
    void cashSaleComputesChangeOnTheServer() throws Exception {
        checkout(UUID.randomUUID().toString(), cash("500"), "305.00", cashier())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.total").value(305.00))
                .andExpect(jsonPath("$.itemCount").value(5))
                .andExpect(jsonPath("$.payment.change").value(195.00))
                .andExpect(jsonPath("$.lines.length()").value(2));
    }

    @Test
    void resendingTheSameRequestNeverSellsTwice() throws Exception {
        String request = UUID.randomUUID().toString();
        String first = checkout(request, cash("305"), null, cashier()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        checkout(request, cash("305"), null, cashier())
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value((Integer) JsonPath.read(first, "$.id")));
        verify(inventory, times(1)).deduct(eq(request), anyList());
    }

    @Test
    void notEnoughCashReturnsTheStock() throws Exception {
        String request = UUID.randomUUID().toString();
        checkout(request, cash("300"), null, cashier())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_CASH"));
        verify(inventory).reverse(eq(request), anyString());
        assertThat(order(request).getStatus()).isEqualTo(SalesOrder.Status.FAILED);
        assertThat(order(request).getStockState()).isEqualTo(SalesOrder.StockState.RELEASED);

        checkout(request, cash("500"), null, cashier())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHECKOUT_FAILED"));
    }

    @Test
    void declinedCardReturnsTheStockAndExplainsWhy() throws Exception {
        String request = UUID.randomUUID().toString();
        checkout(request, card("4000 0000 0000 0002"), null, cashier())
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAYMENT_DECLINED"))
                .andExpect(jsonPath("$.declineCode").value("card_declined"));
        verify(inventory).reverse(eq(request), anyString());
    }

    @Test
    void approvedCardKeepsOnlyTheBrandAndLastFourDigits() throws Exception {
        String body = checkout(UUID.randomUUID().toString(), card("4242 4242 4242 4242"), "305", cashier())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.method").value("CARD"))
                .andExpect(jsonPath("$.payment.cardBrand").value("VISA"))
                .andExpect(jsonPath("$.payment.cardLast4").value("4242"))
                .andExpect(jsonPath("$.payment.authCode").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("4242424242424242").doesNotContain("4242 4242");
    }

    @Test
    void invalidCardNumberIsRejectedBeforeTheGateway() throws Exception {
        checkout(UUID.randomUUID().toString(), card("4242 4242 4242 4241"), null, cashier())
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.declineCode").value("invalid_number"));
    }

    @Test
    void changedPricesStopTheSaleBeforePayment() throws Exception {
        String request = UUID.randomUUID().toString();
        checkout(request, cash("500"), "300.00", cashier())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRICE_CHANGED"))
                .andExpect(jsonPath("$.total").value(305.00));
        verify(inventory).reverse(eq(request), anyString());
    }

    @Test
    void inventoryRefusalNeedsNoCompensation() throws Exception {
        String request = UUID.randomUUID().toString();
        when(inventory.deduct(eq(request), anyList())).thenThrow(new BusinessException(
                HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_STOCK", "Only 2 Pandesal can be sold."));
        checkout(request, cash("500"), null, cashier())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        verify(inventory, never()).reverse(eq(request), anyString());
        assertThat(order(request).getStockState()).isEqualTo(SalesOrder.StockState.NONE);
    }

    @Test
    void unreachableInventoryIsCompensatedAndRetriedLater() throws Exception {
        String request = UUID.randomUUID().toString();
        when(inventory.deduct(eq(request), anyList())).thenThrow(new InventoryUnavailableException());
        when(inventory.reverse(eq(request), anyString())).thenThrow(new InventoryUnavailableException());
        checkout(request, cash("500"), null, cashier())
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("INVENTORY_UNAVAILABLE"));
        assertThat(order(request).getStockState()).isEqualTo(SalesOrder.StockState.RELEASE_PENDING);
    }

    @Test
    void administratorsRefundPaidOrders() throws Exception {
        String request = UUID.randomUUID().toString();
        String body = checkout(request, cash("305"), null, cashier()).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");

        mvc.perform(post("/api/sales/orders/{id}/refund", id).with(cashier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Wrong item\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/sales/orders/{id}/refund", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Wrong item\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"))
                .andExpect(jsonPath("$.payment.status").value("REFUNDED"))
                .andExpect(jsonPath("$.refundedBy").value("owner"));
        verify(inventory).reverse(eq(request), any());
    }

    @Test
    void cashiersSeeOnlyTheirOwnOrders() throws Exception {
        String body = checkout(UUID.randomUUID().toString(), cash("305"), null, cashier())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");
        mvc.perform(get("/api/sales/orders/{id}", id).with(otherCashier())).andExpect(status().isNotFound());
        mvc.perform(get("/api/sales/orders/{id}", id).with(admin())).andExpect(status().isOk());
    }

    @Test
    void summaryAddsUpPaidOrders() throws Exception {
        checkout(UUID.randomUUID().toString(), cash("305"), null, cashier()).andExpect(status().isCreated());
        String today = LocalDate.now(java.time.ZoneId.of("Asia/Manila")).toString();
        mvc.perform(get("/api/sales/reports/summary").param("from", today).param("to", today).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders").isNumber())
                .andExpect(jsonPath("$.topProducts[0].productName").exists())
                .andExpect(jsonPath("$.daily.length()").value(1));
        mvc.perform(get("/api/sales/reports/summary").param("from", today).param("to", today).with(cashier()))
                .andExpect(status().isForbidden());
    }

    // ---- helpers ----

    private ResultActions checkout(String requestId, String payment, String expectedTotal, RequestPostProcessor who)
            throws Exception {
        String body = "{\"requestId\":\"" + requestId + "\",\"lines\":[{\"batchId\":11,\"quantity\":3},"
                + "{\"batchId\":16,\"quantity\":2}]," + (expectedTotal == null ? "" : "\"expectedTotal\":"
                + expectedTotal + ",") + "\"payment\":" + payment + "}";
        return mvc.perform(post("/api/sales/checkout").with(who).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String cash(String tendered) {
        return "{\"method\":\"CASH\",\"cashTendered\":" + tendered + "}";
    }

    private static String card(String number) {
        return "{\"method\":\"CARD\",\"card\":{\"number\":\"" + number + "\",\"expMonth\":12,\"expYear\":"
                + (LocalDate.now().getYear() + 2) + ",\"cvc\":\"123\",\"holderName\":\"Juan Dela Cruz\"}}";
    }

    private SalesOrder order(String requestId) {
        return orders.findByRequestId(requestId).orElseThrow();
    }

    private static RequestPostProcessor cashier() {
        return jwt().jwt(j -> j.subject("demo_cashier").claim("uid", 2).claim("roles", List.of("STAFF")))
                .authorities(new SimpleGrantedAuthority("ROLE_STAFF"));
    }

    private static RequestPostProcessor otherCashier() {
        return jwt().jwt(j -> j.subject("night_cashier").claim("uid", 3).claim("roles", List.of("STAFF")))
                .authorities(new SimpleGrantedAuthority("ROLE_STAFF"));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("owner").claim("uid", 1).claim("roles", List.of("ADMIN")))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
