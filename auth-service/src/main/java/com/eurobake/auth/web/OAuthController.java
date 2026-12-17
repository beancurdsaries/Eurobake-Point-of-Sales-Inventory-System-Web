package com.eurobake.auth.web;

import com.eurobake.auth.config.AuthProperties;
import com.eurobake.auth.config.AuthProperties.ServiceClient;
import com.eurobake.auth.token.TokenService;
import com.eurobake.auth.token.TokenService.IssuedToken;
import com.nimbusds.jose.jwk.JWKSet;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

/**
 * The two OAuth 2.0 endpoints other services need: the public key set and a client-credentials
 * token grant (RFC 6749 section 4.4). Not routed through the public gateway.
 */
@RestController
@RequestMapping("/oauth2")
@Tag(name = "Service tokens")
public class OAuthController {

    private final JWKSet keys;
    private final TokenService tokens;
    private final AuthProperties properties;
    private final Clock clock;

    public OAuthController(JWKSet keys, TokenService tokens, AuthProperties properties, Clock clock) {
        this.keys = keys;
        this.tokens = tokens;
        this.properties = properties;
        this.clock = clock;
    }

    @GetMapping(value = "/jwks", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Public signing keys (JWK Set)")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)))
                .body(keys.toPublicJWKSet().toJSONObject());
    }

    @PostMapping(value = "/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    @Operation(summary = "Client-credentials grant for service-to-service calls")
    public ResponseEntity<Map<String, Object>> token(
            @RequestParam("grant_type") String grantType,
            @RequestParam(value = "client_id", required = false) String clientId,
            @RequestParam(value = "client_secret", required = false) String clientSecret,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        if (!"client_credentials".equals(grantType)) {
            return ResponseEntity.badRequest().body(Map.of("error", "unsupported_grant_type"));
        }
        String[] credentials = basic(authorization).orElse(new String[]{clientId, clientSecret});
        Optional<ServiceClient> client = properties.clients().stream()
                .filter(c -> c.id().equals(credentials[0]) && sameSecret(c.secret(), credentials[1]))
                .findFirst();
        if (client.isEmpty()) {
            return ResponseEntity.status(401).header(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"eurobake\"")
                    .body(Map.of("error", "invalid_client"));
        }
        IssuedToken issued = tokens.forService(client.get());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of(
                "access_token", issued.value(),
                "token_type", "Bearer",
                "expires_in", Duration.between(clock.instant(), issued.expiresAt()).toSeconds(),
                "scope", String.join(" ", client.get().scopes())));
    }

    private static Optional<String[]> basic(String header) {
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) {
            return Optional.empty();
        }
        String decoded;
        try {
            decoded = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException malformed) {
            return Optional.of(new String[]{null, null});
        }
        int colon = decoded.indexOf(':');
        return colon < 0 ? Optional.empty()
                : Optional.of(new String[]{decoded.substring(0, colon), decoded.substring(colon + 1)});
    }

    private static boolean sameSecret(String expected, String given) {
        return given != null && expected != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }
}
