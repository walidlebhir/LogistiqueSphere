-- Module shipment : expéditions, colis, segments, preuves de livraison, incidents.
CREATE TABLE shipment.shipment (
    id                     UUID           PRIMARY KEY,
    booking_id             UUID           NOT NULL REFERENCES booking.booking (id),
    tenant_id              UUID           NOT NULL REFERENCES tenant.tenant (id),
    tracking_number        VARCHAR(30)    NOT NULL,
    guest_tracking_token   VARCHAR(64)    NOT NULL,
    origin_address_id      UUID,
    destination_address_id UUID,
    international          BOOLEAN        NOT NULL DEFAULT FALSE,
    cod_amount             NUMERIC(14, 2),
    cod_currency           VARCHAR(3),
    status                 VARCHAR(20)    NOT NULL,
    return_of_shipment_id  UUID           REFERENCES shipment.shipment (id),
    estimated_delivery_at  TIMESTAMPTZ,
    delivered_at           TIMESTAMPTZ,
    created_at             TIMESTAMPTZ    NOT NULL,
    updated_at             TIMESTAMPTZ    NOT NULL,
    version                BIGINT         NOT NULL,
    CONSTRAINT uq_shipment_tracking_number UNIQUE (tracking_number),
    CONSTRAINT uq_shipment_guest_token UNIQUE (guest_tracking_token),
    CONSTRAINT ck_shipment_cod CHECK ((cod_amount IS NULL) = (cod_currency IS NULL) AND (cod_amount IS NULL OR cod_amount >= 0)),
    CONSTRAINT ck_shipment_status CHECK (status IN ('CREATED', 'READY_FOR_PICKUP', 'PICKED_UP', 'IN_TRANSIT', 'CUSTOMS_HOLD',
        'OUT_FOR_DELIVERY', 'DELIVERED', 'DELIVERY_FAILED', 'RETURNING', 'RETURNED', 'LOST', 'CANCELLED'))
);
CREATE INDEX ix_shipment_booking ON shipment.shipment (booking_id);
CREATE INDEX ix_shipment_tenant_status ON shipment.shipment (tenant_id, status);

CREATE TABLE shipment.parcel (
    id                  UUID           PRIMARY KEY,
    shipment_id         UUID           NOT NULL REFERENCES shipment.shipment (id),
    barcode             VARCHAR(40)    NOT NULL,
    weight_kg           NUMERIC(10, 3) NOT NULL,
    length_cm           NUMERIC(8, 2),
    width_cm            NUMERIC(8, 2),
    height_cm           NUMERIC(8, 2),
    content_description VARCHAR(255),
    declared_value      NUMERIC(14, 2),
    currency            VARCHAR(3),
    fragile             BOOLEAN        NOT NULL DEFAULT FALSE,
    regulated           BOOLEAN        NOT NULL DEFAULT FALSE,
    status              VARCHAR(20)    NOT NULL,
    created_at          TIMESTAMPTZ    NOT NULL,
    updated_at          TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_parcel_barcode UNIQUE (barcode),
    CONSTRAINT ck_parcel_weight CHECK (weight_kg > 0),
    CONSTRAINT ck_parcel_value CHECK ((declared_value IS NULL) = (currency IS NULL))
);
CREATE INDEX ix_parcel_shipment ON shipment.parcel (shipment_id);

CREATE TABLE shipment.transport_leg (
    id                 UUID        PRIMARY KEY,
    shipment_id        UUID        NOT NULL REFERENCES shipment.shipment (id),
    sequence           INTEGER     NOT NULL,
    -- Opérateur du segment : le transporteur ou un partenaire (accès limité à ses segments).
    operator_tenant_id UUID        NOT NULL REFERENCES tenant.tenant (id),
    transport_mode     VARCHAR(10) NOT NULL,
    from_hub_id        UUID,
    to_hub_id          UUID,
    from_address_id    UUID,
    to_address_id      UUID,
    planned_departure  TIMESTAMPTZ,
    planned_arrival    TIMESTAMPTZ,
    actual_departure   TIMESTAMPTZ,
    actual_arrival     TIMESTAMPTZ,
    status             VARCHAR(15) NOT NULL,
    handover_proof_url TEXT,
    created_at         TIMESTAMPTZ NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_transport_leg_sequence UNIQUE (shipment_id, sequence),
    CONSTRAINT ck_transport_leg_mode CHECK (transport_mode IN ('ROAD', 'AIR', 'SEA')),
    CONSTRAINT ck_transport_leg_status CHECK (status IN ('PLANNED', 'ASSIGNED', 'STARTED', 'HANDED_OVER', 'COMPLETED', 'FAILED'))
);
CREATE INDEX ix_transport_leg_operator ON shipment.transport_leg (operator_tenant_id, status);

CREATE TABLE shipment.proof_of_delivery (
    id                   UUID           PRIMARY KEY,
    shipment_id          UUID           NOT NULL REFERENCES shipment.shipment (id),
    mission_id           UUID,
    method               VARCHAR(15)    NOT NULL,
    recipient_name       VARCHAR(150),
    signature_url        TEXT,
    photo_url            TEXT,
    otp_verified         BOOLEAN        NOT NULL DEFAULT FALSE,
    cod_collected_amount NUMERIC(14, 2),
    cod_currency         VARCHAR(3),
    delivered_at         TIMESTAMPTZ    NOT NULL,
    latitude             NUMERIC(9, 6),
    longitude            NUMERIC(9, 6),
    created_at           TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_proof_of_delivery_shipment UNIQUE (shipment_id),
    CONSTRAINT ck_proof_method CHECK (method IN ('SIGNATURE', 'OTP', 'PHOTO'))
);

CREATE TABLE shipment.incident (
    id            UUID        PRIMARY KEY,
    tenant_id     UUID        NOT NULL REFERENCES tenant.tenant (id),
    shipment_id   UUID        REFERENCES shipment.shipment (id),
    parcel_id     UUID        REFERENCES shipment.parcel (id),
    mission_id    UUID,
    vehicle_id    UUID,
    type          VARCHAR(20) NOT NULL,
    description   TEXT,
    evidence_urls JSONB,
    status        VARCHAR(15) NOT NULL,
    reported_by   UUID        NOT NULL REFERENCES tenant.employee (id),
    resolved_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_incident_type CHECK (type IN ('LOSS', 'DAMAGE', 'ABSENT', 'BREAKDOWN', 'REFUSAL', 'DELAY', 'ACCIDENT')),
    CONSTRAINT ck_incident_status CHECK (status IN ('OPEN', 'ESCALATED', 'RESOLVED'))
);
CREATE INDEX ix_incident_tenant_status ON shipment.incident (tenant_id, status);
