package com.zerotrust.gateway.dto;

import java.time.Instant;
import java.util.Map;

public record ResourceResponse(
    String resourceId,
    String resourceType,
    String status,
    String caller,
    String message,
    Map<String, Object> data,
    Instant verifiedAt
) {
    public static ResourceResponse success(String resourceId, String caller, Map<String, Object> data) {
        return new ResourceResponse(
            resourceId,
            "financial_resource",
            "AUTHORIZED",
            caller,
            "Zero Trust Gate 1 (Identity) and Gate 2 (ReBAC Authorization) passed successfully.",
            data,
            Instant.now()
        );
    }
}
