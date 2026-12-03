-- ==============================================================================
-- V1__initial_schema.sql
-- Zero Trust Consent Gateway: Baseline Core Schema
-- ==============================================================================

-- 1. Users: Synced from Keycloak (id = Keycloak sub claim)
CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 2. Fintech Apps: Third-party applications requesting access
CREATE TABLE IF NOT EXISTS fintech_apps (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    category VARCHAR(100),
    description TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- 3. Consents: The core resource tracking permission lifecycle
CREATE TABLE IF NOT EXISTS consents (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    app_id UUID NOT NULL REFERENCES fintech_apps(id) ON DELETE RESTRICT,
    requested_scopes TEXT[] NOT NULL,
    granted_scopes TEXT[] NOT NULL,
    status VARCHAR(50) NOT NULL CHECK (status IN ('pending', 'active', 'revoked', 'expired', 'stale')),
    granted_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE,
    last_accessed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_consents_user_app ON consents(user_id, app_id);
CREATE INDEX idx_consents_status ON consents(status);

-- 4. Access Logs: Every API call made under a consent (feeds AI + audit)
CREATE TABLE IF NOT EXISTS access_logs (
    id UUID PRIMARY KEY,
    consent_id UUID REFERENCES consents(id) ON DELETE SET NULL,
    endpoint VARCHAR(255) NOT NULL,
    timestamp TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    allowed BOOLEAN NOT NULL
);

CREATE INDEX idx_access_logs_consent ON access_logs(consent_id);

-- 5. Audit Events: Admin-facing append-only log
CREATE TABLE IF NOT EXISTS audit_events (
    id UUID PRIMARY KEY,
    actor_id UUID,
    action VARCHAR(100) NOT NULL,
    target_id UUID,
    details JSONB,
    timestamp TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX idx_audit_events_timestamp ON audit_events(timestamp DESC);

-- ==============================================================================
-- Seed Baseline Data for Sprint 0 / Development Verification
-- ==============================================================================

-- Seed test user 'alice' (Matches Keycloak test user UUID)
INSERT INTO users (id, email, created_at)
VALUES ('e4b52e6e-7b7e-4071-87a3-832f2ec43201', 'alice@example.com', CURRENT_TIMESTAMP)
ON CONFLICT (id) DO NOTHING;

-- Seed test fintech app 'budgetly'
INSERT INTO fintech_apps (id, name, category, description, created_at)
VALUES ('b0123456-7b7e-4071-87a3-832f2ec43202', 'Budgetly', 'Personal Finance', 'Automated budget tracking and insights', CURRENT_TIMESTAMP)
ON CONFLICT (id) DO NOTHING;
