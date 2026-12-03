-- Migration V2: Allow 'stale' status in consents check constraint
ALTER TABLE consents DROP CONSTRAINT IF EXISTS consents_status_check;
ALTER TABLE consents ADD CONSTRAINT consents_status_check CHECK (status IN ('pending', 'active', 'revoked', 'expired', 'stale'));
