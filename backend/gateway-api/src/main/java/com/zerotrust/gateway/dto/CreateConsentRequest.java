package com.zerotrust.gateway.dto;

import java.util.List;
import java.util.UUID;

public record CreateConsentRequest(
    UUID userId,
    UUID appId,
    String resourceId,
    List<String> requestedScopes,
    Integer durationDays
) {}
