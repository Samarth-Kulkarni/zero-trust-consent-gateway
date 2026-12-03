package com.zerotrust.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "openfga")
public record OpenFgaProperties(
    String baseUrl,
    String storeId,
    String modelId
) {
    public OpenFgaProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8082";
        }
    }
}
