-- Module fleet : véhicules des transporteurs.
CREATE TABLE fleet.vehicle (
    id                UUID           PRIMARY KEY,
    tenant_id         UUID           NOT NULL REFERENCES tenant.tenant (id),
    agency_id         UUID,
    plate_number      VARCHAR(20)    NOT NULL,
    type              VARCHAR(20)    NOT NULL,
    max_weight_kg     NUMERIC(10, 2) NOT NULL,
    max_volume_m3     NUMERIC(10, 2) NOT NULL,
    insurance_expiry  DATE,
    inspection_expiry DATE,
    status            VARCHAR(20)    NOT NULL,
    created_at        TIMESTAMPTZ    NOT NULL,
    updated_at        TIMESTAMPTZ    NOT NULL,
    version           BIGINT         NOT NULL,
    CONSTRAINT uq_vehicle_tenant_plate UNIQUE (tenant_id, plate_number),
    CONSTRAINT ck_vehicle_type CHECK (type IN ('MOTORBIKE', 'VAN', 'TRUCK', 'SEMI_TRAILER')),
    CONSTRAINT ck_vehicle_capacity CHECK (max_weight_kg > 0 AND max_volume_m3 > 0),
    CONSTRAINT ck_vehicle_status CHECK (status IN ('AVAILABLE', 'IN_USE', 'MAINTENANCE', 'OUT_OF_SERVICE'))
);
CREATE INDEX ix_vehicle_tenant_status ON fleet.vehicle (tenant_id, status);
