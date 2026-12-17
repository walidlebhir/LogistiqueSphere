-- Module settlement : commissions et reversements (montants immuables, ajustements explicites).
CREATE TABLE settlement.commission (
    id                   UUID           PRIMARY KEY,
    booking_id           UUID           NOT NULL REFERENCES booking.booking (id),
    tenant_id            UUID           NOT NULL REFERENCES tenant.tenant (id),
    odoo_rule_ref        VARCHAR(50)    NOT NULL,
    rate_percent         NUMERIC(5, 2)  NOT NULL,
    base_amount          NUMERIC(14, 2) NOT NULL,
    commission_amount    NUMERIC(14, 2) NOT NULL,
    carrier_gross_amount NUMERIC(14, 2) NOT NULL,
    currency             VARCHAR(3)     NOT NULL,
    adjusted_amount      NUMERIC(14, 2),
    odoo_sync_status     VARCHAR(15)    NOT NULL,
    created_at           TIMESTAMPTZ    NOT NULL,
    updated_at           TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_commission_booking UNIQUE (booking_id),
    CONSTRAINT ck_commission_rate CHECK (rate_percent BETWEEN 0 AND 100),
    CONSTRAINT ck_commission_split CHECK (base_amount = commission_amount + carrier_gross_amount),
    CONSTRAINT ck_commission_sync CHECK (odoo_sync_status IN ('PENDING', 'SENT', 'ACKNOWLEDGED', 'FAILED'))
);
CREATE INDEX ix_commission_sync ON settlement.commission (odoo_sync_status);

CREATE TABLE settlement.settlement (
    id                   UUID           PRIMARY KEY,
    tenant_id            UUID           NOT NULL REFERENCES tenant.tenant (id),
    period_start         DATE           NOT NULL,
    period_end           DATE           NOT NULL,
    currency             VARCHAR(3)     NOT NULL,
    gross_amount         NUMERIC(14, 2) NOT NULL,
    commission_total     NUMERIC(14, 2) NOT NULL,
    refunds_total        NUMERIC(14, 2) NOT NULL,
    net_amount           NUMERIC(14, 2) NOT NULL,
    psp_payout_reference VARCHAR(100),
    odoo_ref             VARCHAR(50),
    status               VARCHAR(15)    NOT NULL,
    paid_at              TIMESTAMPTZ,
    created_at           TIMESTAMPTZ    NOT NULL,
    updated_at           TIMESTAMPTZ    NOT NULL,
    version              BIGINT         NOT NULL,
    CONSTRAINT uq_settlement_payout_reference UNIQUE (psp_payout_reference),
    CONSTRAINT ck_settlement_period CHECK (period_end >= period_start),
    CONSTRAINT ck_settlement_net CHECK (net_amount = gross_amount - commission_total - refunds_total),
    CONSTRAINT ck_settlement_status CHECK (status IN ('PENDING', 'ELIGIBLE', 'ON_HOLD', 'PROCESSING', 'PAID', 'FAILED', 'RECONCILED'))
);
CREATE INDEX ix_settlement_tenant_status ON settlement.settlement (tenant_id, status);

CREATE TABLE settlement.settlement_line (
    id                UUID           PRIMARY KEY,
    settlement_id     UUID           NOT NULL REFERENCES settlement.settlement (id),
    booking_id        UUID           NOT NULL REFERENCES booking.booking (id),
    commission_id     UUID           REFERENCES settlement.commission (id),
    gross_amount      NUMERIC(14, 2) NOT NULL,
    commission_amount NUMERIC(14, 2) NOT NULL,
    refunds_amount    NUMERIC(14, 2) NOT NULL,
    net_amount        NUMERIC(14, 2) NOT NULL,
    created_at        TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_settlement_line_booking UNIQUE (settlement_id, booking_id),
    CONSTRAINT ck_settlement_line_net CHECK (net_amount = gross_amount - commission_amount - refunds_amount)
);
