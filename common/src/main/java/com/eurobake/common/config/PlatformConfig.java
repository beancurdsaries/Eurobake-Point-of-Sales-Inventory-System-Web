package com.eurobake.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/** Shared infrastructure beans. The bakery's business day follows {@code eurobake.zone}. */
@Configuration
@EnableCaching
@EnableScheduling
public class PlatformConfig {

    @Bean
    Clock clock(@Value("${eurobake.zone:Asia/Manila}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }

    @Bean
    OpenAPI openApi(@Value("${spring.application.name}") String name,
                    @Value("${eurobake.api-description:}") String description) {
        return new OpenAPI()
                .info(new Info().title("Eurobake " + name).version("1.0.0").description(description))
                .components(new Components().addSecuritySchemes("bearer", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
