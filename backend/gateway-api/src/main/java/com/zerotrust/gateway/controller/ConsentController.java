package com.zerotrust.gateway.controller;

import com.zerotrust.gateway.dto.ConsentResponse;
import com.zerotrust.gateway.dto.CreateConsentRequest;
import com.zerotrust.gateway.service.ConsentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/consents")
public class ConsentController {

    private final ConsentService consentService;

    public ConsentController(ConsentService consentService) {
        this.consentService = consentService;
    }

    @PostMapping
    public ResponseEntity<ConsentResponse> createConsent(
        @RequestBody(required = false) CreateConsentRequest request,
        @AuthenticationPrincipal Jwt jwt
    ) {
        CreateConsentRequest effectiveRequest = request;
        if (effectiveRequest == null) {
            effectiveRequest = new CreateConsentRequest(
                ConsentService.DEFAULT_ALICE_ID,
                ConsentService.DEFAULT_BUDGETLY_ID,
                "account_123",
                List.of("accounts:read", "balances:read"),
                30
            );
        }
        ConsentResponse response = consentService.createConsent(effectiveRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<ConsentResponse>> getConsents(
        @RequestParam(name = "userId", required = false) UUID userId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID effectiveUserId = userId != null ? userId : ConsentService.DEFAULT_ALICE_ID;
        List<ConsentResponse> consents = consentService.getConsents(effectiveUserId);
        return ResponseEntity.ok(consents);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConsentResponse> getConsentById(@PathVariable("id") UUID id) {
        return consentService.getConsentById(id)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ConsentResponse> patchConsent(
        @PathVariable("id") UUID id,
        @RequestBody(required = false) Map<String, Object> body,
        @AuthenticationPrincipal Jwt jwt
    ) {
        String resourceId = body != null && body.containsKey("resourceId") ? (String) body.get("resourceId") : null;
        UUID actorId = jwt != null && jwt.getSubject() != null ? parseUuidSafe(jwt.getSubject()) : null;

        ConsentResponse response = consentService.revokeConsent(id, actorId, resourceId);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ConsentResponse> deleteConsent(
        @PathVariable("id") UUID id,
        @RequestParam(name = "resourceId", required = false) String resourceId,
        @AuthenticationPrincipal Jwt jwt
    ) {
        UUID actorId = jwt != null && jwt.getSubject() != null ? parseUuidSafe(jwt.getSubject()) : null;
        ConsentResponse response = consentService.revokeConsent(id, actorId, resourceId);
        return ResponseEntity.ok(response);
    }

    private UUID parseUuidSafe(String val) {
        try {
            return UUID.fromString(val);
        } catch (Exception ex) {
            return ConsentService.DEFAULT_ALICE_ID;
        }
    }
}
