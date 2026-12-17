package com.eurobake.inventory;

import com.eurobake.inventory.domain.Product;
import com.eurobake.inventory.domain.Repositories.ProductRepository;
import com.eurobake.inventory.domain.Repositories.StockBatchRepository;
import com.eurobake.inventory.domain.Repositories.StockMovementRepository;
import com.eurobake.inventory.domain.StockBatch;
import com.eurobake.inventory.domain.StockMovement;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class InventoryFlowTest {

    /** 10:00 in Manila on 1 June 2026. */
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T02:00:00Z"), ZoneId.of("Asia/Manila"));
    static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return CLOCK;
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ProductRepository products;

    @Autowired
    StockBatchRepository batches;

    @Autowired
    StockMovementRepository movements;

    @Autowired
    TransactionTemplate tx;

    @Test
    void receivedStockIsSoldSoonestExpiryFirst() throws Exception {
        long id = createProduct("Pan de Coco " + suffix(), "12.50", 5);
        receive(id, TODAY, TODAY.plusDays(4), 10).andExpect(status().isCreated());
        receive(id, TODAY.minusDays(1), TODAY.plusDays(2), 3).andExpect(status().isCreated());
        receive(id, TODAY, TODAY.plusDays(4), 5).andExpect(jsonPath("$.quantity").value(15));

        String name = products.findById(id).orElseThrow().getName();
        mvc.perform(as(get("/api/inventory/batches/sellable").param("q", name), staff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].expiresOn").value(TODAY.plusDays(2).toString()))
                .andExpect(jsonPath("$[0].daysLeft").value(2))
                .andExpect(jsonPath("$[1].quantity").value(15));
        mvc.perform(as(get("/api/inventory/products").param("q", name), staff()))
                .andExpect(jsonPath("$[0].onHand").value(18))
                .andExpect(jsonPath("$[0].lowStock").value(false));
    }

    @Test
    void stockMustBeReceivedByTodayAndExpireAfterToday() throws Exception {
        long id = createProduct("Hopia " + suffix(), "20", 1);
        receive(id, TODAY, TODAY, 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ALREADY_EXPIRED"));
        receive(id, TODAY.plusDays(1), TODAY.plusDays(3), 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FUTURE_DELIVERY"));
    }

    @Test
    void onlyAdministratorsChangeTheCatalogue() throws Exception {
        mvc.perform(as(post("/api/inventory/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Siopao\",\"unitPrice\":30,\"criticalLevel\":2}"), staff()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/inventory/products")).andExpect(status().isUnauthorized());
    }

    @Test
    void deductionsNeedTheServiceScope() throws Exception {
        long batch = batchWith(5);
        mvc.perform(as(deduction(UUID.randomUUID().toString(), batch, 1), admin()))
                .andExpect(status().isForbidden());
    }

    @Test
    void aRepeatedDeductionIsAppliedOnce() throws Exception {
        long batch = batchWith(5);
        String request = UUID.randomUUID().toString();
        mvc.perform(as(deduction(request, batch, 2), service()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lines[0].quantity").value(2))
                .andExpect(jsonPath("$.lines[0].unitPrice").value(15.0));
        mvc.perform(as(deduction(request, batch, 2), service()))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.replayed").value(true));
        assertThat(quantity(batch)).isEqualTo(3);
    }

    @Test
    void insufficientStockTakesNothing() throws Exception {
        long plenty = batchWith(10);
        long scarce = batchWith(1);
        String body = "{\"requestId\":\"" + UUID.randomUUID() + "\",\"lines\":[{\"batchId\":" + plenty
                + ",\"quantity\":4},{\"batchId\":" + scarce + ",\"quantity\":2}]}";
        mvc.perform(as(post("/internal/deductions").contentType(MediaType.APPLICATION_JSON).content(body), service()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.available").value(1));
        assertThat(quantity(plenty)).isEqualTo(10);
        assertThat(quantity(scarce)).isEqualTo(1);
    }

    @Test
    void reversalRestocksOnceAndTheLedgerBalances() throws Exception {
        long batch = batchWith(6);
        String request = UUID.randomUUID().toString();
        mvc.perform(as(deduction(request, batch, 4), service())).andExpect(status().isCreated());
        reverse(request).andExpect(status().isOk())
                .andExpect(jsonPath("$.unitsRestocked").value(4))
                .andExpect(jsonPath("$.wasApplied").value(true));
        reverse(request).andExpect(jsonPath("$.unitsRestocked").value(0));
        assertThat(quantity(batch)).isEqualTo(6);
        assertThat(ledgerTotal(batch)).isEqualTo(6);

        mvc.perform(as(deduction(request, batch, 4), service()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REQUEST_REVERSED"));
    }

    @Test
    void aReversalThatArrivesFirstBlocksTheLateDeduction() throws Exception {
        long batch = batchWith(3);
        String request = UUID.randomUUID().toString();
        reverse(request).andExpect(jsonPath("$.wasApplied").value(false));
        mvc.perform(as(deduction(request, batch, 1), service())).andExpect(status().isConflict());
        assertThat(quantity(batch)).isEqualTo(3);
    }

    @Test
    void expirySweepWritesOffBatchesWhoseDateHasArrived() throws Exception {
        Long expiredBatch = tx.execute(status -> {
            Product product = products.save(new Product("Old Ensaymada " + suffix(), new BigDecimal("30.00"), 1,
                    CLOCK.instant()));
            StockBatch batch = batches.save(new StockBatch(product, TODAY.minusDays(3), TODAY));
            batch.add(7);
            movements.save(StockMovement.received(batch, 7, "test", null, CLOCK.instant()));
            return batch.getId();
        });
        mvc.perform(as(post("/api/inventory/expiry-sweep"), admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.units").value(7));
        assertThat(quantity(expiredBatch)).isZero();
        assertThat(ledgerTotal(expiredBatch)).isZero();
        mvc.perform(as(get("/api/inventory/movements").param("kind", "EXPIRED"), admin()))
                .andExpect(jsonPath("$.content[0].quantity").value(-7))
                // The write-off keeps the price, so the alerts page can show the value lost.
                .andExpect(jsonPath("$.content[0].unitPrice").value(30.00));
    }

    @Test
    void alertsListLowStockAndBatchesExpiringWithinThreeDays() throws Exception {
        long id = createProduct("Monay " + suffix(), "8", 20);
        receive(id, TODAY, TODAY.plusDays(2), 5).andExpect(status().isCreated());
        String alerts = mvc.perform(as(get("/api/inventory/alerts"), staff()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> low = JsonPath.read(alerts, "$.lowStock[*].id");
        List<Integer> expiring = JsonPath.read(alerts, "$.expiringSoon[*].productId");
        assertThat(low).contains((int) id);
        assertThat(expiring).contains((int) id);
    }

    // ---- helpers ----

    private long createProduct(String name, String price, int criticalLevel) throws Exception {
        String body = mvc.perform(as(post("/api/inventory/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"unitPrice\":" + price + ",\"criticalLevel\":"
                                + criticalLevel + "}"), admin()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long batchWith(int units) throws Exception {
        long product = createProduct("Crinkle " + suffix(), "15", 0);
        String body = receive(product, TODAY, TODAY.plusDays(5), units).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions receive(long product, LocalDate received, LocalDate expires, int units) throws Exception {
        return mvc.perform(as(post("/api/inventory/products/{id}/batches", product)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receivedOn\":\"" + received + "\",\"expiresOn\":\"" + expires + "\",\"quantity\":"
                        + units + "}"), admin()));
    }

    private static MockHttpServletRequestBuilder deduction(String request, long batch, int units) {
        return post("/internal/deductions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestId\":\"" + request + "\",\"lines\":[{\"batchId\":" + batch + ",\"quantity\":"
                        + units + "}]}");
    }

    private ResultActions reverse(String request) throws Exception {
        return mvc.perform(as(post("/internal/deductions/{id}/reversal", request)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test\"}"), service()));
    }

    private int quantity(long batch) {
        return batches.findById(batch).orElseThrow().getQuantity();
    }

    private int ledgerTotal(long batch) {
        return movements.findAll().stream().filter(m -> m.getBatch().getId() == batch)
                .mapToInt(StockMovement::getQuantity).sum();
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, RequestPostProcessor who) {
        return request.with(who);
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("owner").claim("roles", List.of("ADMIN")))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static RequestPostProcessor staff() {
        return jwt().jwt(j -> j.subject("cashier").claim("roles", List.of("STAFF")))
                .authorities(new SimpleGrantedAuthority("ROLE_STAFF"));
    }

    private static RequestPostProcessor service() {
        return jwt().jwt(j -> j.subject("sales-service").claim("scope", "inventory.write"))
                .authorities(new SimpleGrantedAuthority("SCOPE_inventory.write"));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
