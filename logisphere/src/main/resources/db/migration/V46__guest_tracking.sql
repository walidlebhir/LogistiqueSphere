ALTER TABLE shipment.shipment ADD COLUMN tracking_final_at TIMESTAMPTZ;
ALTER TABLE shipment.shipment ADD COLUMN guest_tracking_revoked_at TIMESTAMPTZ;
-- Historical terminal shipments without a reliable terminal timestamp fail closed.
UPDATE shipment.shipment SET tracking_final_at = delivered_at WHERE status = 'DELIVERED';
CREATE TABLE notification.guest_tracking_notice (
    shipment_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    recipient_phone VARCHAR(100),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING','MISSING_CONTACT','SENT','CANCELLED')),
    occurred_at TIMESTAMPTZ NOT NULL,
    next_attempt_at TIMESTAMPTZ NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    sent_at TIMESTAMPTZ
);
CREATE INDEX ix_guest_notice_due ON notification.guest_tracking_notice(next_attempt_at) WHERE status = 'PENDING';
