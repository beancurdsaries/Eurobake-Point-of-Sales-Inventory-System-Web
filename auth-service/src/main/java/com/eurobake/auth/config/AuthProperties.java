package com.eurobake.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * @param privateKey    PKCS#8 PEM used to sign tokens. Leave blank in development to generate one per start.
 * @param clients       services allowed to use the client-credentials grant, with the scopes they receive
 */
@ConfigurationProperties("eurobake.auth")
public record AuthProperties(String issuer,
                             Duration tokenTtl,
                             Duration serviceTokenTtl,
                             int maxFailedAttempts,
                             int hashIterations,
                             String privateKey,
                             List<ServiceClient> clients) {

    public record ServiceClient(String id, String secret, List<String> scopes) {
    }

    public AuthProperties {
        clients = clients == null ? List.of() : List.copyOf(clients);
    }
}
