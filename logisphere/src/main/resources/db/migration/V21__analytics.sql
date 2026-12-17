-- Module analytics : modèles de lecture (jamais source de vérité).
CREATE TABLE analytics.daily_carrier_metric (
    id                  UUID           PRIMARY KEY,
    tenant_id           UUID           NOT NULL,
    metric_date         DATE           NOT NULL,
    currency            VARCHAR(3)     NOT NULL,
    bookings_confirmed  BIGINT         NOT NULL DEFAULT 0,
    shipments_delivered BIGINT         NOT NULL DEFAULT 0,
    deliveries_failed   BIGINT         NOT NULL DEFAULT 0,
    gross_amount        NUMERIC(14, 2) NOT NULL DEFAULT 0,
    commission_amount   NUMERIC(14, 2) NOT NULL DEFAULT 0,
    computed_at         TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_daily_carrier_metric UNIQUE (tenant_id, metric_date, currency)
);
