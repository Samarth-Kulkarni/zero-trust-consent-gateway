package com.zerotrust.gateway.controller;

import com.zerotrust.gateway.entity.AuditEventEntity;
import com.zerotrust.gateway.service.AuditService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/events")
    public ResponseEntity<List<AuditEventEntity>> getAuditEvents(
        @RequestParam(name = "actorId", required = false) UUID actorId,
        @RequestParam(name = "action", required = false) String action,
        @RequestParam(name = "limit", required = false, defaultValue = "50") int limit
    ) {
        List<AuditEventEntity> events = auditService.getAuditEvents(actorId, action, limit);
        return ResponseEntity.ok(events);
    }
}
