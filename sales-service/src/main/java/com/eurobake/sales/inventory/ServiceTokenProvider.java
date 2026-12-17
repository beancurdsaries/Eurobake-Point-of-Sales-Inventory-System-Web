package com.eurobake.sales.inventory;

import com.eurobake.common.error.BusinessException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Instant;

/**
 * Obtains and caches a client-credentials token from the auth service, renewing it a minute
 * before it expires. Thread-safe; concurrent checkouts share one token.
 */
@Component
public class ServiceTokenProvider {

    record TokenResponse(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("expires_in") long expiresIn) {
    }

    private final RestClient auth;
    private final SalesClientProperties properties;
    private final Clock clock;

    private String token;
    private Instant renewAt = Instant.EPOCH;

    public ServiceTokenProvider(RestClient.Builder builder, SalesClientProperties properties, Clock clock) {
        this.auth = builder.clone().baseUrl(properties.authUrl()).build();
        this.properties = properties;
        this.clock = clock;
    }

    public synchronized String token() {
        if (token != null && clock.instant().isBefore(renewAt)) {
            return token;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        try {
            TokenResponse response = auth.post().uri("/oauth2/token")
                    .headers(h -> h.setBasicAuth(properties.clientId(), properties.clientSecret()))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
            if (response == null || response.accessToken() == null) {
                throw new RestClientException("Empty token response");
            }
            token = response.accessToken();
            renewAt = clock.instant().plusSeconds(Math.max(response.expiresIn() - 60, 0));
            return token;
        } catch (RestClientException failure) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE",
                    "The sign-in service is not responding. Try again shortly.");
        }
    }

    public synchronized void invalidate() {
        token = null;
    }
}
