package com.zerotrust.gateway.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "access_logs")
public class AccessLogEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "consent_id")
    private UUID consentId;

    @Column(name = "endpoint", nullable = false)
    private String endpoint;

    @Column(name = "timestamp", nullable = false, updatable = false)
    private OffsetDateTime timestamp;

    @Column(name = "allowed", nullable = false)
    private Boolean allowed;

    public AccessLogEntity() {}

    public AccessLogEntity(UUID id, UUID consentId, String endpoint, OffsetDateTime timestamp, Boolean allowed) {
        this.id = id != null ? id : UUID.randomUUID();
        this.consentId = consentId;
        this.endpoint = endpoint;
        this.timestamp = timestamp != null ? timestamp : OffsetDateTime.now();
        this.allowed = allowed;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getConsentId() {
        return consentId;
    }

    public void setConsentId(UUID consentId) {
        this.consentId = consentId;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public OffsetDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(OffsetDateTime timestamp) {
        this.timestamp = timestamp;
    }

    public Boolean getAllowed() {
        return allowed;
    }

    public void setAllowed(Boolean allowed) {
        this.allowed = allowed;
    }
}
