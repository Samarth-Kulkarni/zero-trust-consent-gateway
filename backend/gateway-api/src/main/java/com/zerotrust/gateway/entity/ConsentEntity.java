package com.zerotrust.gateway.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "consents")
public class ConsentEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "app_id", nullable = false)
    private UUID appId;

    @Column(name = "requested_scopes", columnDefinition = "text[]", nullable = false)
    private String[] requestedScopes;

    @Column(name = "granted_scopes", columnDefinition = "text[]", nullable = false)
    private String[] grantedScopes;

    @Column(name = "status", nullable = false, length = 50)
    private String status;

    @Column(name = "granted_at")
    private OffsetDateTime grantedAt;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "last_accessed_at")
    private OffsetDateTime lastAccessedAt;

    public ConsentEntity() {}

    public ConsentEntity(
        UUID id,
        UUID userId,
        UUID appId,
        String[] requestedScopes,
        String[] grantedScopes,
        String status,
        OffsetDateTime grantedAt,
        OffsetDateTime expiresAt,
        OffsetDateTime lastAccessedAt
    ) {
        this.id = id;
        this.userId = userId;
        this.appId = appId;
        this.requestedScopes = requestedScopes != null ? requestedScopes : new String[0];
        this.grantedScopes = grantedScopes != null ? grantedScopes : new String[0];
        this.status = status;
        this.grantedAt = grantedAt;
        this.expiresAt = expiresAt;
        this.lastAccessedAt = lastAccessedAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public UUID getAppId() {
        return appId;
    }

    public void setAppId(UUID appId) {
        this.appId = appId;
    }

    public String[] getRequestedScopes() {
        return requestedScopes;
    }

    public void setRequestedScopes(String[] requestedScopes) {
        this.requestedScopes = requestedScopes;
    }

    public String[] getGrantedScopes() {
        return grantedScopes;
    }

    public void setGrantedScopes(String[] grantedScopes) {
        this.grantedScopes = grantedScopes;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public OffsetDateTime getGrantedAt() {
        return grantedAt;
    }

    public void setGrantedAt(OffsetDateTime grantedAt) {
        this.grantedAt = grantedAt;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(OffsetDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public OffsetDateTime getLastAccessedAt() {
        return lastAccessedAt;
    }

    public void setLastAccessedAt(OffsetDateTime lastAccessedAt) {
        this.lastAccessedAt = lastAccessedAt;
    }
}
