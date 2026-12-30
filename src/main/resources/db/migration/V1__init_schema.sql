CREATE TABLE golden_members (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    member_id VARCHAR(64) NOT NULL,
    first_name VARCHAR(128) NOT NULL,
    last_name VARCHAR(128) NOT NULL,
    sex VARCHAR(16),
    birth_year INTEGER,
    preferred_language VARCHAR(16),
    phone_raw VARCHAR(64),
    phone_normalized VARCHAR(32),
    phone_valid BOOLEAN NOT NULL DEFAULT FALSE,
    care_manager VARCHAR(128) NOT NULL,
    risk_level VARCHAR(32) NOT NULL,
    risk_rank INTEGER NOT NULL,
    source_open_gaps VARCHAR(512) NOT NULL DEFAULT '',
    closed_gaps VARCHAR(512) NOT NULL DEFAULT '',
    open_gaps VARCHAR(512) NOT NULL DEFAULT '',
    open_gaps_count INTEGER NOT NULL DEFAULT 0,
    last_contact_at TIMESTAMP WITH TIME ZONE,
    last_contact_outcome VARCHAR(64),
    last_contact_source VARCHAR(32) NOT NULL DEFAULT 'EXPORT',
    pref_phone BOOLEAN NOT NULL DEFAULT FALSE,
    pref_sms BOOLEAN NOT NULL DEFAULT FALSE,
    do_not_contact BOOLEAN NOT NULL DEFAULT FALSE,
    deceased_date DATE,
    contactable BOOLEAN NOT NULL DEFAULT TRUE,
    suppression_reason VARCHAR(64),
    snapshot_date DATE,
    source_schema_version VARCHAR(16) NOT NULL DEFAULT 'v1',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_golden_member UNIQUE (tenant_id, member_id)
);

CREATE INDEX idx_golden_members_cm_priority
    ON golden_members (tenant_id, care_manager, contactable, open_gaps_count, risk_rank);

CREATE TABLE recent_claims (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    member_id VARCHAR(64) NOT NULL,
    code VARCHAR(64) NOT NULL,
    service_date DATE NOT NULL,
    received_date DATE,
    note VARCHAR(64) NOT NULL,
    closes_gap BOOLEAN NOT NULL DEFAULT FALSE,
    ingested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_recent_claim UNIQUE (tenant_id, member_id, code, service_date, note)
);

CREATE INDEX idx_recent_claims_member ON recent_claims (tenant_id, member_id);

CREATE TABLE contact_outcomes (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    member_id VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    outcome VARCHAR(64) NOT NULL,
    channel VARCHAR(32) NOT NULL DEFAULT 'phone',
    care_manager VARCHAR(128),
    notes VARCHAR(500),
    contacted_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_outcome_idempotency UNIQUE (tenant_id, idempotency_key)
);

CREATE INDEX idx_contact_outcomes_member ON contact_outcomes (tenant_id, member_id, contacted_at);

CREATE TABLE ingest_runs (
    id BIGSERIAL PRIMARY KEY,
    run_id VARCHAR(64) NOT NULL UNIQUE,
    tenant_id VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128),
    source_version VARCHAR(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    members_read INTEGER NOT NULL DEFAULT 0,
    members_inserted INTEGER NOT NULL DEFAULT 0,
    members_updated INTEGER NOT NULL DEFAULT 0,
    members_unchanged INTEGER NOT NULL DEFAULT 0,
    claims_read INTEGER NOT NULL DEFAULT 0,
    gaps_closed INTEGER NOT NULL DEFAULT 0,
    records_rejected INTEGER NOT NULL DEFAULT 0,
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    error_code VARCHAR(128)
);

CREATE UNIQUE INDEX uq_ingest_run_idem
    ON ingest_runs (tenant_id, idempotency_key);

CREATE TABLE ingest_rejects (
    id BIGSERIAL PRIMARY KEY,
    run_id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) NOT NULL,
    source_file VARCHAR(128) NOT NULL,
    record_index INTEGER NOT NULL,
    record_type VARCHAR(32) NOT NULL,
    member_id_ref VARCHAR(64),
    reason VARCHAR(256) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_ingest_rejects_run ON ingest_rejects (tenant_id, run_id);

CREATE TABLE member_audit_events (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    member_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    details VARCHAR(256) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_member_audit_member ON member_audit_events (tenant_id, member_id, created_at);
