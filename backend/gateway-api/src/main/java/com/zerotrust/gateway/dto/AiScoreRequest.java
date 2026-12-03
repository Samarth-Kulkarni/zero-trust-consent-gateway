package com.zerotrust.gateway.dto;

import java.util.List;

public record AiScoreRequest(
    String appId,
    String appCategory,
    List<String> requestedScopes,
    UserHistory userHistory
) {
    public record UserHistory(
        int priorAppsCount,
        double avgScopeBreadth,
        int timeSinceLastUse,
        double historicalAccessFrequency
    ) {}
}
