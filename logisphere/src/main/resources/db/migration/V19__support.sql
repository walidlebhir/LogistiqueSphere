-- Module support : références vers les tickets Odoo Helpdesk.
CREATE TABLE support.support_ticket_reference (
    id                UUID        PRIMARY KEY,
    odoo_ticket_id    VARCHAR(50) NOT NULL,
    opened_by_user_id UUID        NOT NULL REFERENCES identity.app_user (id),
    tenant_id         UUID,
    booking_id        UUID,
    shipment_id       UUID,
    parcel_id         UUID,
    category          VARCHAR(20) NOT NULL,
    status            VARCHAR(20) NOT NULL,
    last_synced_at    TIMESTAMPTZ NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_support_odoo_ticket UNIQUE (odoo_ticket_id),
    CONSTRAINT ck_support_category CHECK (category IN ('LOST', 'DAMAGED', 'DELAY', 'PAYMENT', 'SUBSCRIPTION', 'OTHER')),
    CONSTRAINT ck_support_status CHECK (status IN ('OPEN', 'IN_PROGRESS', 'WAITING_CUSTOMER', 'ESCALATED', 'RESOLVED', 'CLOSED'))
);
CREATE INDEX ix_support_opened_by ON support.support_ticket_reference (opened_by_user_id);
