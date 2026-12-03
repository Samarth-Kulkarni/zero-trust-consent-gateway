package com.zerotrust.gateway.service;

import com.zerotrust.gateway.entity.AccessLogEntity;
import com.zerotrust.gateway.entity.AuditEventEntity;
import com.zerotrust.gateway.repository.AccessLogRepository;
import com.zerotrust.gateway.repository.AuditEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository auditEventRepository;
    private final AccessLogRepository accessLogRepository;

    public AuditService(AuditEventRepository auditEventRepository, AccessLogRepository accessLogRepository) {
        this.auditEventRepository = auditEventRepository;
        this.accessLogRepository = accessLogRepository;
    }

    @Transactional
    public void logEvent(UUID actorId, String action, UUID targetId, String detailsJson) {
        try {
            AuditEventEntity event = new AuditEventEntity(
                UUID.randomUUID(),
                actorId,
                action,
                targetId,
                detailsJson,
                OffsetDateTime.now()
            );
            auditEventRepository.save(event);
            log.info("Audit event logged: action='{}', actorId='{}', targetId='{}'", action, actorId, targetId);
        } catch (Exception ex) {
            log.error("Failed to log audit event: {}", ex.getMessage(), ex);
        }
    }

    @Transactional
    public void logAccess(UUID consentId, String endpoint, boolean allowed) {
        try {
            AccessLogEntity accessLog = new AccessLogEntity(
                UUID.randomUUID(),
                consentId,
                endpoint,
                OffsetDateTime.now(),
                allowed
            );
            accessLogRepository.save(accessLog);
            log.debug("Access log recorded: endpoint='{}', allowed={}, consentId='{}'", endpoint, allowed, consentId);
        } catch (Exception ex) {
            log.error("Failed to record access log: {}", ex.getMessage(), ex);
        }
    }

    @Transactional(readOnly = true)
    public java.util.List<AuditEventEntity> getAuditEvents(UUID actorId, String action, Integer limit) {
        java.util.List<AuditEventEntity> list;
        if (actorId != null && action != null && !action.isBlank()) {
            list = auditEventRepository.findByActorIdAndActionOrderByTimestampDesc(actorId, action);
        } else if (actorId != null) {
            list = auditEventRepository.findByActorIdOrderByTimestampDesc(actorId);
        } else if (action != null && !action.isBlank()) {
            list = auditEventRepository.findByActionOrderByTimestampDesc(action);
        } else {
            list = auditEventRepository.findAllByOrderByTimestampDesc();
        }

        int max = (limit != null && limit > 0) ? limit : 50;
        return list.stream().limit(max).toList();
    }
}
