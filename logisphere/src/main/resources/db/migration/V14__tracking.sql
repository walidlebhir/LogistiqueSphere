-- Module tracking : événements de suivi en ajout seul, dédupliqués par clé d'idempotence.
CREATE TABLE tracking.tracking_event (
    id                UUID        PRIMARY KEY,
    shipment_id       UUID        NOT NULL REFERENCES shipment.shipment (id),
    parcel_id         UUID,
    transport_leg_id  UUID,
    mission_id        UUID,
    event_type        VARCHAR(30) NOT NULL,
    occurred_at       TIMESTAMPTZ NOT NULL,
    received_at       TIMESTAMPTZ NOT NULL,
    latitude          NUMERIC(9, 6),
    longitude         NUMERIC(9, 6),
    actor_employee_id UUID,
    source            VARCHAR(15) NOT NULL,
    idempotency_key   VARCHAR(100) NOT NULL,
    payload           JSONB,
    CONSTRAINT uq_tracking_event_idempotency UNIQUE (idempotency_key),
    CONSTRAINT ck_tracking_event_source CHECK (source IN ('DRIVER_APP', 'HUB_SCAN', 'PARTNER_API', 'SYSTEM'))
);
CREATE INDEX ix_tracking_event_shipment_time ON tracking.tracking_event (shipment_id, occurred_at);
