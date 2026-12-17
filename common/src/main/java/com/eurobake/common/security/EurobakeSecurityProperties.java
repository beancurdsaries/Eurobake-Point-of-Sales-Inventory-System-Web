package com.eurobake.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Paths each service serves without a token, such as login and API documentation. */
@ConfigurationProperties("eurobake.security")
public record EurobakeSecurityProperties(List<String> publicPaths) {

    public EurobakeSecurityProperties {
        publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
    }
}
