package com.eurobake.sales.inventory;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Where the sales service finds its collaborators, and how long it waits for them. */
@ConfigurationProperties("eurobake.sales.clients")
public record SalesClientProperties(String inventoryUrl, String authUrl, String clientId, String clientSecret,
                                    Duration connectTimeout, Duration readTimeout) {
}
