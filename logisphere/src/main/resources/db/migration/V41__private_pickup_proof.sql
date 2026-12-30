-- Private, validated pickup proof payload; no client-provided object URL.
CREATE TABLE document.pickup_proof (
    id UUID PRIMARY KEY REFERENCES document.document_metadata(id),
    tenant_id UUID NOT NULL REFERENCES tenant.tenant(id),
    mission_id UUID NOT NULL REFERENCES dispatch.mission(id),
    assignment_id UUID NOT NULL REFERENCES dispatch.driver_assignment(id),
    actor_employee_id UUID NOT NULL,
    kind VARCHAR(24) NOT NULL CHECK (kind IN ('RECOVERY_SIGNATURE', 'RECOVERY_PHOTO', 'DAMAGE_PHOTO')),
    content BYTEA NOT NULL CHECK (octet_length(content) BETWEEN 1 AND 5242880)
);
CREATE INDEX ix_pickup_proof_scope ON document.pickup_proof(tenant_id, mission_id, assignment_id);
CREATE UNIQUE INDEX uq_tracking_linked_pickup ON tracking.tracking_event(mission_id)
    WHERE event_type = 'SCAN_PICKUP' AND payload ? 'pickupCommandVersion';
