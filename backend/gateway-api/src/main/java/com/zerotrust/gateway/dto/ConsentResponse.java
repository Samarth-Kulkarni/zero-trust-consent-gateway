package com.zerotrust.gateway.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ConsentResponse(
    UUID id,
    UUID userId,
    UUID appId,
    String appName,
    List<String> requestedScopes,
    List<String> grantedScopes,
    String status,
    OffsetDateTime grantedAt,
    OffsetDateTime expiresAt,
    OffsetDateTime lastAccessedAt
) {}
