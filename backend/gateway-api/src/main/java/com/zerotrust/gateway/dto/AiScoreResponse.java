package com.zerotrust.gateway.dto;

import java.util.List;

public record AiScoreResponse(
    List<String> recommendedScopes,
    int suggestedDurationDays,
    double riskScore,
    String riskLevel,
    List<String> flags
) {}
