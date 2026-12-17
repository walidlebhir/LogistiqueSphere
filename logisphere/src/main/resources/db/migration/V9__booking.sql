-- Module booking : réservations (propriété partagée client / transporteur).
CREATE TABLE booking.booking (
    id                   UUID           PRIMARY KEY,
    reference            VARCHAR(20)    NOT NULL,
    channel              VARCHAR(15)    NOT NULL,
    customer_id          UUID           NOT NULL,
    tenant_id            UUID           NOT NULL REFERENCES tenant.tenant (id),
    quote_id             UUID,
    sender_address_id    UUID           NOT NULL,
    recipient_address_id UUID           NOT NULL,
    pickup_mode          VARCHAR(15)    NOT NULL,
    pickup_slot_start    TIMESTAMPTZ,
    pickup_slot_end      TIMESTAMPTZ,
    instructions         TEXT,
    total_amount         NUMERIC(14, 2),
    currency             VARCHAR(3),
    quote_snapshot       JSONB,
    commission_snapshot  JSONB,
    status               VARCHAR(20)    NOT NULL,
    rejection_reason     TEXT,
    idempotency_key      VARCHAR(100),
    created_at           TIMESTAMPTZ    NOT NULL,
    updated_at           TIMESTAMPTZ    NOT NULL,
    confirmed_at         TIMESTAMPTZ,
    cancelled_at         TIMESTAMPTZ,
    version              BIGINT         NOT NULL,
    CONSTRAINT uq_booking_reference UNIQUE (reference),
    CONSTRAINT uq_booking_quote UNIQUE (quote_id),
    CONSTRAINT uq_booking_customer_idempotency UNIQUE (customer_id, idempotency_key),
    CONSTRAINT ck_booking_channel CHECK (channel IN ('MARKETPLACE', 'DIRECT', 'API')),
    CONSTRAINT ck_booking_pickup_mode CHECK (pickup_mode IN ('HOME_PICKUP', 'AGENCY_DROPOFF', 'RELAY_DROPOFF')),
    CONSTRAINT ck_booking_status CHECK (status IN ('DRAFT', 'QUOTED', 'PENDING_PAYMENT', 'PENDING_ACCEPTANCE', 'CONFIRMED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_booking_money CHECK ((total_amount IS NULL) = (currency IS NULL) AND (total_amount IS NULL OR total_amount >= 0)),
    CONSTRAINT ck_booking_slot CHECK (pickup_slot_end IS NULL OR pickup_slot_start IS NULL OR pickup_slot_end > pickup_slot_start)
);
-- File des demandes du transporteur et historique client.
CREATE INDEX ix_booking_tenant_status ON booking.booking (tenant_id, status, created_at);
CREATE INDEX ix_booking_customer ON booking.booking (customer_id, created_at);
