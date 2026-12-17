-- Module audit : journal en ajout seul.
CREATE TABLE audit.audit_event (
    id             UUID        PRIMARY KEY,
    tenant_id      UUID,
    actor_user_id  UUID,
    action         VARCHAR(50) NOT NULL,
    entity_type    VARCHAR(50),
    entity_id      UUID,
    correlation_id VARCHAR(64),
    ip_address     VARCHAR(45),
    details        JSONB,
    occurred_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_audit_event_tenant_time ON audit.audit_event (tenant_id, occurred_at);
