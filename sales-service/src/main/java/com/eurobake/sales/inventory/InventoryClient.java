package com.eurobake.sales.inventory;

import com.eurobake.common.error.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Typed client for the inventory service's internal saga API. Calls carry a service token and the
 * current trace context (the injected builder is instrumented by Micrometer), so one checkout is
 * one trace across both services.
 */
@Component
public class InventoryClient {

    private static final Logger log = LoggerFactory.getLogger(InventoryClient.class);

    public record Line(Long batchId, int quantity) {
    }

    public record DeductedLine(Long batchId, Long productId, String productName, BigDecimal unitPrice,
                               int quantity, LocalDate expiresOn) {
    }

    public record Deduction(String requestId, List<DeductedLine> lines, boolean replayed) {
    }

    public record Reversal(String requestId, int unitsRestocked, int unitsWrittenOff, boolean wasApplied) {
    }

    /** The call did not complete, so whether stock was taken is unknown. Callers must compensate. */
    public static class InventoryUnavailableException extends BusinessException {
        public InventoryUnavailableException() {
            super(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_UNAVAILABLE",
                    "Stock could not be checked right now. Nothing was charged. Try again shortly.");
        }
    }

    private final RestClient inventory;
    private final ServiceTokenProvider tokens;
    private final ObjectMapper json;

    public InventoryClient(RestClient.Builder builder, SalesClientProperties properties,
                           ServiceTokenProvider tokens, ObjectMapper json) {
        ClientHttpRequestFactorySettings timeouts = ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(properties.connectTimeout())
                .withReadTimeout(properties.readTimeout());
        this.inventory = builder.clone()
                .baseUrl(properties.inventoryUrl())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(timeouts))
                .build();
        this.tokens = tokens;
        this.json = json;
    }

    public Deduction deduct(String requestId, List<Line> lines) {
        return call(() -> inventory.post().uri("/internal/deductions")
                .headers(h -> h.setBearerAuth(tokens.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("requestId", requestId, "lines", lines))
                .retrieve()
                .body(Deduction.class));
    }

    public Reversal reverse(String requestId, String reason) {
        return call(() -> inventory.post().uri("/internal/deductions/{id}/reversal", requestId)
                .headers(h -> h.setBearerAuth(tokens.token()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("reason", reason))
                .retrieve()
                .body(Reversal.class));
    }

    private <T> T call(Supplier<T> request) {
        try {
            try {
                return request.get();
            } catch (HttpClientErrorException.Unauthorized expired) {
                tokens.invalidate();
                return request.get();
            }
        } catch (RestClientResponseException response) {
            HttpStatusCode status = response.getStatusCode();
            if (status.is4xxClientError()) {
                throw fromProblem(response);
            }
            log.warn("Inventory answered {}: {}", status.value(), response.getResponseBodyAsString());
            throw new InventoryUnavailableException();
        } catch (RestClientException unreachable) {
            log.warn("Inventory call failed: {}", unreachable.getMessage());
            throw new InventoryUnavailableException();
        }
    }

    /** Re-throws the inventory service's own problem (for example INSUFFICIENT_STOCK) to the cashier. */
    private BusinessException fromProblem(RestClientResponseException response) {
        HttpStatus status = HttpStatus.valueOf(response.getStatusCode().value());
        try {
            JsonNode body = json.readTree(response.getResponseBodyAsString());
            Map<String, Object> details = new HashMap<>();
            for (Iterator<Map.Entry<String, JsonNode>> it = body.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> field = it.next();
                if (!List.of("type", "title", "status", "detail", "instance", "code", "traceId").contains(field.getKey())) {
                    details.put(field.getKey(), json.treeToValue(field.getValue(), Object.class));
                }
            }
            return new BusinessException(status, body.path("code").asText("INVENTORY_REJECTED"),
                    body.path("detail").asText("The inventory service refused the request."), details);
        } catch (Exception unreadable) {
            return new BusinessException(status, "INVENTORY_REJECTED", "The inventory service refused the request.");
        }
    }
}
