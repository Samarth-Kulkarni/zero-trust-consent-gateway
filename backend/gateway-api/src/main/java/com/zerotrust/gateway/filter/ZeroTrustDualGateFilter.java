package com.zerotrust.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.gateway.dto.ErrorResponse;
import com.zerotrust.gateway.entity.ConsentEntity;
import com.zerotrust.gateway.repository.ConsentRepository;
import com.zerotrust.gateway.service.AuditService;
import com.zerotrust.gateway.service.AuthorizationClient;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ZeroTrustDualGateFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ZeroTrustDualGateFilter.class);
    private static final Pattern RESOURCE_PATH_PATTERN = Pattern.compile("^/resource/([^/?#]+).*$");

    private final AuthorizationClient authorizationClient;
    private final ConsentRepository consentRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ZeroTrustDualGateFilter(
        AuthorizationClient authorizationClient,
        ConsentRepository consentRepository,
        AuditService auditService,
        ObjectMapper objectMapper
    ) {
        this.authorizationClient = authorizationClient;
        this.consentRepository = consentRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        String path = request.getRequestURI();
        Matcher matcher = RESOURCE_PATH_PATTERN.matcher(path);

        if (!matcher.matches()) {
            filterChain.doFilter(request, response);
            return;
        }

        String resourceId = matcher.group(1);
        String targetObject = "financial_resource:" + resourceId;

        // Gate 1 check: Is identity present in SecurityContext?
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Jwt jwt)) {
            // Unauthenticated requests are handled by SecurityConfig AuthenticationEntryPoint
            filterChain.doFilter(request, response);
            return;
        }

        // Extract user identity from Keycloak JWT claims
        String username = jwt.getClaimAsString("preferred_username");
        if (username == null || username.isBlank()) {
            username = jwt.getSubject();
        }

        // Optional app identity header for third-party simulations (e.g. X-App-Id: budgetly)
        String appHeader = request.getHeader("X-App-Id");
        String subjectIdentifier = (appHeader != null && !appHeader.isBlank())
            ? "app:" + appHeader
            : "user:" + username;

        log.info("Zero Trust Gate 2 check executing: Caller='{}', Resource='{}', Path='{}'",
            subjectIdentifier, targetObject, path);

        // Gate 2: OpenFGA ReBAC Check
        boolean allowed = authorizationClient.check(subjectIdentifier, "can_access", targetObject);

        if (!allowed) {
            log.warn("Zero Trust Gate 2 DENIED: Caller='{}' has no 'can_access' relation to '{}'",
                subjectIdentifier, targetObject);

            UUID userUuid = parseUuidSafe(jwt.getSubject());
            auditService.logAccess(null, path, false);
            auditService.logEvent(
                userUuid,
                "ACCESS_DENIED_REBAC",
                null,
                String.format("{\"caller\":\"%s\",\"target\":\"%s\",\"reason\":\"ReBAC denied\"}", subjectIdentifier, targetObject)
            );

            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            ErrorResponse error = ErrorResponse.of(
                "not_authorized",
                String.format("Zero Trust Gate 2 check failed: ReBAC policy denied access to '%s' for caller '%s'",
                    targetObject, subjectIdentifier),
                HttpStatus.FORBIDDEN.value(),
                path
            );

            objectMapper.writeValue(response.getOutputStream(), error);
            return;
        }

        // Gate 3: Check PostgreSQL Consent Status (Belt-and-suspenders check)
        UUID userUuid = parseUuidSafe(jwt.getSubject());
        List<ConsentEntity> userConsents = consentRepository.findByUserId(userUuid);

        ConsentEntity activeConsent = userConsents.stream()
            .filter(c -> "active".equalsIgnoreCase(c.getStatus()))
            .filter(c -> c.getExpiresAt() == null || c.getExpiresAt().isAfter(OffsetDateTime.now()))
            .findFirst()
            .orElse(null);

        if (activeConsent == null && !userConsents.isEmpty()) {
            boolean anyRevoked = userConsents.stream().anyMatch(c -> "revoked".equalsIgnoreCase(c.getStatus()));
            boolean anyExpired = userConsents.stream().anyMatch(c -> c.getExpiresAt() != null && c.getExpiresAt().isBefore(OffsetDateTime.now()));

            log.warn("Zero Trust Gate 3 DENIED: No active consent found for user='{}' (revoked={}, expired={})",
                userUuid, anyRevoked, anyExpired);

            auditService.logAccess(null, path, false);
            auditService.logEvent(
                userUuid,
                anyRevoked ? "ACCESS_DENIED_REVOKED_CONSENT" : "ACCESS_DENIED_EXPIRED_CONSENT",
                null,
                String.format("{\"reason\":\"No active consent in DB (revoked=%b, expired=%b)\"}", anyRevoked, anyExpired)
            );

            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ErrorResponse error = ErrorResponse.of(
                anyRevoked ? "consent_revoked" : "consent_expired",
                anyRevoked
                    ? "Zero Trust Gate 3 check failed: Consent has been revoked in database."
                    : "Zero Trust Gate 3 check failed: Consent validity window has expired.",
                HttpStatus.FORBIDDEN.value(),
                path
            );
            objectMapper.writeValue(response.getOutputStream(), error);
            return;
        }

        log.info("Zero Trust Gates PASSED: Caller='{}' is authorized for '{}'",
            subjectIdentifier, targetObject);

        // Audit log allowed access
        auditService.logAccess(activeConsent != null ? activeConsent.getId() : null, path, true);
        if (activeConsent != null) {
            activeConsent.setLastAccessedAt(OffsetDateTime.now());
            consentRepository.save(activeConsent);
        }

        // Store resolved caller on request attribute for controller use
        request.setAttribute("zt_caller", subjectIdentifier);
        request.setAttribute("zt_resource", targetObject);

        filterChain.doFilter(request, response);
    }

    private UUID parseUuidSafe(String val) {
        if (val == null || val.isBlank()) {
            return UUID.fromString("e4b52e6e-7b7e-4071-87a3-832f2ec43201");
        }
        try {
            return UUID.fromString(val);
        } catch (Exception ex) {
            return UUID.fromString("e4b52e6e-7b7e-4071-87a3-832f2ec43201");
        }
    }
}
