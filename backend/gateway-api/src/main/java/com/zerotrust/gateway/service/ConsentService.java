package com.zerotrust.gateway.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.gateway.dto.ConsentResponse;
import com.zerotrust.gateway.dto.CreateConsentRequest;
import com.zerotrust.gateway.entity.ConsentEntity;
import com.zerotrust.gateway.entity.FintechAppEntity;
import com.zerotrust.gateway.entity.UserEntity;
import com.zerotrust.gateway.repository.ConsentRepository;
import com.zerotrust.gateway.repository.FintechAppRepository;
import com.zerotrust.gateway.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Service
public class ConsentService {

    private static final Logger log = LoggerFactory.getLogger(ConsentService.class);

    private final ConsentRepository consentRepository;
    private final UserRepository userRepository;
    private final FintechAppRepository fintechAppRepository;
    private final AuthorizationClient authorizationClient;
    private final AuditService auditService;
    private final AiEngineClient aiEngineClient;
    private final ObjectMapper objectMapper;

    // Default seeded UUIDs from V1 migration
    public static final UUID DEFAULT_ALICE_ID = UUID.fromString("e4b52e6e-7b7e-4071-87a3-832f2ec43201");
    public static final UUID DEFAULT_BUDGETLY_ID = UUID.fromString("b0123456-7b7e-4071-87a3-832f2ec43202");

    public ConsentService(
        ConsentRepository consentRepository,
        UserRepository userRepository,
        FintechAppRepository fintechAppRepository,
        AuthorizationClient authorizationClient,
        AuditService auditService,
        AiEngineClient aiEngineClient,
        ObjectMapper objectMapper
    ) {
        this.consentRepository = consentRepository;
        this.userRepository = userRepository;
        this.fintechAppRepository = fintechAppRepository;
        this.authorizationClient = authorizationClient;
        this.auditService = auditService;
        this.aiEngineClient = aiEngineClient;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ConsentResponse createConsent(CreateConsentRequest request) {
        UUID userId = request.userId() != null ? request.userId() : DEFAULT_ALICE_ID;
        UUID appId = request.appId() != null ? request.appId() : DEFAULT_BUDGETLY_ID;

        UserEntity user = userRepository.findById(userId).orElseGet(() -> {
            UserEntity newUser = new UserEntity(userId, "alice@example.com", OffsetDateTime.now());
            return userRepository.save(newUser);
        });

        FintechAppEntity app = fintechAppRepository.findById(appId).orElseGet(() -> {
            FintechAppEntity newApp = new FintechAppEntity(appId, "Budgetly", "Personal Finance", "Personal budgeting app", OffsetDateTime.now());
            return fintechAppRepository.save(newApp);
        });

        String resourceId = (request.resourceId() != null && !request.resourceId().isBlank())
            ? request.resourceId()
            : "account_123";

        List<String> requestedScopes = (request.requestedScopes() != null && !request.requestedScopes().isEmpty())
            ? request.requestedScopes()
            : List.of("accounts:read", "balances:read");

        // Build user history for AI scoring
        List<ConsentEntity> existingConsents = consentRepository.findByUserId(userId);
        int priorApps = existingConsents.size();
        double avgBreadth = priorApps > 0
            ? existingConsents.stream().mapToInt(c -> c.getGrantedScopes() != null ? c.getGrantedScopes().length : 0).average().orElse(1.0)
            : 1.0;

        com.zerotrust.gateway.dto.AiScoreRequest aiRequest = new com.zerotrust.gateway.dto.AiScoreRequest(
            appId.toString(),
            app.getCategory() != null ? app.getCategory() : "personal_finance",
            requestedScopes,
            new com.zerotrust.gateway.dto.AiScoreRequest.UserHistory(priorApps, avgBreadth, 0, 0.0)
        );

        com.zerotrust.gateway.dto.AiScoreResponse aiResponse = aiEngineClient.scoreConsent(aiRequest);
        log.info("AI evaluation for consent request: riskScore={}, level={}, flags={}",
            aiResponse.riskScore(), aiResponse.riskLevel(), aiResponse.flags());

        List<String> grantedScopes = (aiResponse.recommendedScopes() != null && !aiResponse.recommendedScopes().isEmpty())
            ? aiResponse.recommendedScopes()
            : requestedScopes;

        int durationDays = (request.durationDays() != null && request.durationDays() > 0)
            ? request.durationDays()
            : (aiResponse.suggestedDurationDays() > 0 ? aiResponse.suggestedDurationDays() : 30);

        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime expiresAt = now.plusDays(durationDays);

        UUID consentId = UUID.randomUUID();
        ConsentEntity consent = new ConsentEntity(
            consentId,
            userId,
            appId,
            requestedScopes.toArray(new String[0]),
            grantedScopes.toArray(new String[0]),
            "active",
            now,
            expiresAt,
            null
        );

        consent = consentRepository.save(consent);
        log.info("Saved consent record in PostgreSQL: id='{}', user='{}', app='{}'", consentId, userId, appId);

        // Dynamic OpenFGA tuple write
        String userSubject = "user:" + (user.getEmail().contains("@") ? user.getEmail().split("@")[0] : user.getEmail());
        String appSubject = "app:" + app.getName().toLowerCase();
        String targetObject = "financial_resource:" + resourceId;

        boolean userTupleWritten = authorizationClient.writeTuple(userSubject, "can_access", targetObject);
        boolean appTupleWritten = authorizationClient.writeTuple(appSubject, "can_access", targetObject);

        log.info("OpenFGA dynamic tuple sync on consent grant: userTuple={}, appTuple={}", userTupleWritten, appTupleWritten);

        // Audit logging with AI evaluation metrics
        try {
            Map<String, Object> details = Map.of(
                "consentId", consentId,
                "resourceId", resourceId,
                "requestedScopes", requestedScopes,
                "grantedScopes", grantedScopes,
                "aiRiskScore", aiResponse.riskScore(),
                "aiRiskLevel", aiResponse.riskLevel(),
                "aiFlags", aiResponse.flags(),
                "userSubject", userSubject,
                "appSubject", appSubject
            );
            auditService.logEvent(userId, "CONSENT_GRANTED", consentId, objectMapper.writeValueAsString(details));
        } catch (Exception ex) {
            log.warn("Failed to serialize audit details: {}", ex.getMessage());
        }

        return toResponse(consent, app.getName());
    }

    @Transactional(readOnly = true)
    public List<ConsentResponse> getConsents(UUID userId) {
        UUID effectiveUserId = userId != null ? userId : DEFAULT_ALICE_ID;
        List<ConsentEntity> entities = consentRepository.findByUserId(effectiveUserId);

        Map<UUID, String> appNames = new HashMap<>();
        for (FintechAppEntity app : fintechAppRepository.findAll()) {
            appNames.put(app.getId(), app.getName());
        }

        return entities.stream()
            .map(c -> toResponse(c, appNames.getOrDefault(c.getAppId(), "Unknown App")))
            .toList();
    }

    @Transactional(readOnly = true)
    public Optional<ConsentResponse> getConsentById(UUID consentId) {
        return consentRepository.findById(consentId).map(c -> {
            String appName = fintechAppRepository.findById(c.getAppId())
                .map(FintechAppEntity::getName)
                .orElse("Unknown App");
            return toResponse(c, appName);
        });
    }

    @Transactional
    public ConsentResponse revokeConsent(UUID consentId, UUID actorId, String resourceIdOverride) {
        ConsentEntity consent = consentRepository.findById(consentId)
            .orElseThrow(() -> new IllegalArgumentException("Consent not found with ID: " + consentId));

        consent.setStatus("revoked");
        consent = consentRepository.save(consent);
        log.info("Consent revoked in PostgreSQL: id='{}'", consentId);

        UserEntity user = userRepository.findById(consent.getUserId()).orElse(null);
        FintechAppEntity app = fintechAppRepository.findById(consent.getAppId()).orElse(null);

        String userSubject = user != null
            ? "user:" + (user.getEmail().contains("@") ? user.getEmail().split("@")[0] : user.getEmail())
            : "user:alice";

        String appSubject = app != null
            ? "app:" + app.getName().toLowerCase()
            : "app:budgetly";

        String targetResource = (resourceIdOverride != null && !resourceIdOverride.isBlank())
            ? "financial_resource:" + resourceIdOverride
            : "financial_resource:account_123";

        // Dynamic OpenFGA tuple delete
        boolean userTupleDeleted = authorizationClient.deleteTuple(userSubject, "can_access", targetResource);
        boolean appTupleDeleted = authorizationClient.deleteTuple(appSubject, "can_access", targetResource);

        log.info("OpenFGA dynamic tuple sync on consent revoke: userDeleted={}, appDeleted={}",
            userTupleDeleted, appTupleDeleted);

        // Audit logging
        try {
            Map<String, Object> details = Map.of(
                "consentId", consentId,
                "revokedBy", actorId != null ? actorId : consent.getUserId(),
                "userSubject", userSubject,
                "appSubject", appSubject,
                "targetResource", targetResource
            );
            auditService.logEvent(
                actorId != null ? actorId : consent.getUserId(),
                "CONSENT_REVOKED",
                consentId,
                objectMapper.writeValueAsString(details)
            );
        } catch (Exception ex) {
            log.warn("Failed to serialize audit details: {}", ex.getMessage());
        }

        String appName = app != null ? app.getName() : "Unknown App";
        return toResponse(consent, appName);
    }

    private ConsentResponse toResponse(ConsentEntity entity, String appName) {
        return new ConsentResponse(
            entity.getId(),
            entity.getUserId(),
            entity.getAppId(),
            appName,
            entity.getRequestedScopes() != null ? List.of(entity.getRequestedScopes()) : List.of(),
            entity.getGrantedScopes() != null ? List.of(entity.getGrantedScopes()) : List.of(),
            entity.getStatus(),
            entity.getGrantedAt(),
            entity.getExpiresAt(),
            entity.getLastAccessedAt()
        );
    }
}
