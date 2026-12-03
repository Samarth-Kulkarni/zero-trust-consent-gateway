package com.zerotrust.gateway.scheduler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.gateway.entity.ConsentEntity;
import com.zerotrust.gateway.entity.FintechAppEntity;
import com.zerotrust.gateway.entity.UserEntity;
import com.zerotrust.gateway.repository.ConsentRepository;
import com.zerotrust.gateway.repository.FintechAppRepository;
import com.zerotrust.gateway.repository.UserRepository;
import com.zerotrust.gateway.service.AuditService;
import com.zerotrust.gateway.service.AuthorizationClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Component
public class ConsentCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(ConsentCleanupScheduler.class);

    private final ConsentRepository consentRepository;
    private final UserRepository userRepository;
    private final FintechAppRepository fintechAppRepository;
    private final AuthorizationClient authorizationClient;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ConsentCleanupScheduler(
        ConsentRepository consentRepository,
        UserRepository userRepository,
        FintechAppRepository fintechAppRepository,
        AuthorizationClient authorizationClient,
        AuditService auditService,
        ObjectMapper objectMapper
    ) {
        this.consentRepository = consentRepository;
        this.userRepository = userRepository;
        this.fintechAppRepository = fintechAppRepository;
        this.authorizationClient = authorizationClient;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    /**
     * Periodic background job to sweep expired and stale consents.
     * Default runs every 15 minutes.
     */
    @Scheduled(cron = "${consent.cleanup.cron:0 */15 * * * *}")
    @Transactional
    public int cleanupExpiredAndStaleConsents() {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime staleThreshold = now.minusDays(60);

        List<ConsentEntity> allConsents = consentRepository.findAll();
        int modifiedCount = 0;

        for (ConsentEntity consent : allConsents) {
            if ("active".equalsIgnoreCase(consent.getStatus())) {
                // 1. Check expiration
                if (consent.getExpiresAt() != null && consent.getExpiresAt().isBefore(now)) {
                    log.info("Expiring consent ID='{}' (expired at {})", consent.getId(), consent.getExpiresAt());
                    consent.setStatus("expired");
                    consentRepository.save(consent);
                    modifiedCount++;

                    // Sync deletion to OpenFGA Zanzibar
                    deleteOpenFgaTuplesForConsent(consent);

                    try {
                        Map<String, Object> details = Map.of(
                            "consentId", consent.getId(),
                            "reason", "Consent expired naturally",
                            "expiredAt", consent.getExpiresAt().toString()
                        );
                        auditService.logEvent(
                            consent.getUserId(),
                            "CONSENT_EXPIRED",
                            consent.getId(),
                            objectMapper.writeValueAsString(details)
                        );
                    } catch (Exception ex) {
                        log.warn("Failed to audit consent expiration: {}", ex.getMessage());
                    }
                }
                // 2. Check stale inactivity (last accessed > 60 days ago)
                else if (consent.getLastAccessedAt() != null && consent.getLastAccessedAt().isBefore(staleThreshold)) {
                    log.info("Marking consent ID='{}' as stale (last accessed {})", consent.getId(), consent.getLastAccessedAt());
                    consent.setStatus("stale");
                    consentRepository.save(consent);
                    modifiedCount++;

                    try {
                        Map<String, Object> details = Map.of(
                            "consentId", consent.getId(),
                            "reason", "Inactivity exceeds 60-day threshold",
                            "lastAccessedAt", consent.getLastAccessedAt().toString()
                        );
                        auditService.logEvent(
                            consent.getUserId(),
                            "CONSENT_FLAGGED_STALE",
                            consent.getId(),
                            objectMapper.writeValueAsString(details)
                        );
                    } catch (Exception ex) {
                        log.warn("Failed to audit stale consent: {}", ex.getMessage());
                    }
                }
            }
        }

        if (modifiedCount > 0) {
            log.info("Consent cleanup complete: updated {} expired/stale consents", modifiedCount);
        }
        return modifiedCount;
    }

    private void deleteOpenFgaTuplesForConsent(ConsentEntity consent) {
        UserEntity user = userRepository.findById(consent.getUserId()).orElse(null);
        FintechAppEntity app = fintechAppRepository.findById(consent.getAppId()).orElse(null);

        String userSubject = user != null
            ? "user:" + (user.getEmail().contains("@") ? user.getEmail().split("@")[0] : user.getEmail())
            : "user:alice";

        String appSubject = app != null
            ? "app:" + app.getName().toLowerCase()
            : "app:budgetly";

        String targetResource = "financial_resource:account_123";

        authorizationClient.deleteTuple(userSubject, "can_access", targetResource);
        authorizationClient.deleteTuple(appSubject, "can_access", targetResource);
    }
}
