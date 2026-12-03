package com.zerotrust.gateway.service;

import com.zerotrust.gateway.dto.AiScoreRequest;
import com.zerotrust.gateway.dto.AiScoreResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

@Service
public class AiEngineClient {

    private static final Logger log = LoggerFactory.getLogger(AiEngineClient.class);

    private final RestClient restClient;
    private final String baseUrl;

    public AiEngineClient(
        RestClient restClient,
        @Value("${ai-engine.base-url:http://localhost:8000}") String baseUrl
    ) {
        this.restClient = restClient;
        this.baseUrl = baseUrl;
    }

    public AiScoreResponse scoreConsent(AiScoreRequest request) {
        try {
            log.info("Invoking AI Engine /score at: {} for app: {}", baseUrl, request.appId());
            AiScoreResponse response = restClient.post()
                .uri(baseUrl + "/score")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AiScoreResponse.class);

            if (response != null) {
                log.info("AI Engine response: riskScore={}, level={}, recommendedScopes={}",
                    response.riskScore(), response.riskLevel(), response.recommendedScopes());
                return response;
            }
        } catch (Exception ex) {
            log.warn("AI Engine unreachable or returned error ({}). Applying local Least Privilege fallback rules.", ex.getMessage());
        }

        return evaluateLocalFallback(request);
    }

    private AiScoreResponse evaluateLocalFallback(AiScoreRequest request) {
        boolean isFirstTime = request.userHistory() != null && request.userHistory().priorAppsCount() == 0;
        int count = request.requestedScopes() != null ? request.requestedScopes().size() : 0;
        boolean hasWrite = request.requestedScopes() != null && request.requestedScopes().stream().anyMatch(s -> s.contains(":write"));

        double score = 0.20;
        List<String> flags = new ArrayList<>();
        if (isFirstTime) {
            score += 0.20;
            flags.add("first_time_app_request");
        }
        if (count > 3) {
            score += 0.25;
            flags.add("excessive_scope_requested");
        }
        if (hasWrite) {
            score += 0.30;
            flags.add("sensitive_write_permission_requested");
        }

        score = Math.min(0.95, Math.max(0.10, score));
        String level = score >= 0.65 ? "HIGH" : (score >= 0.35 ? "MEDIUM" : "LOW");

        List<String> recommended = new ArrayList<>(request.requestedScopes() != null ? request.requestedScopes() : List.of());
        if (count > 3 && isFirstTime) {
            recommended = recommended.stream()
                .filter(s -> List.of("accounts:read", "balances:read").contains(s))
                .toList();
            if (recommended.isEmpty()) recommended = List.of("accounts:read");
            flags.add("least_privilege_minimal_read_enforced");
        }

        if (score >= 0.65 && hasWrite) {
            recommended = recommended.stream().filter(s -> !s.contains(":write")).toList();
            flags.add("sensitive_scopes_trimmed_due_to_risk");
        }

        int duration = score >= 0.65 ? 7 : (score >= 0.35 ? 30 : 90);
        return new AiScoreResponse(recommended, duration, score, level, flags);
    }
}
