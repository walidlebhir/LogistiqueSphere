-- Module dispatch : missions, colis traités, affectations chauffeur/véhicule.
CREATE TABLE dispatch.mission (
    id               UUID        PRIMARY KEY,
    tenant_id        UUID        NOT NULL REFERENCES tenant.tenant (id),
    transport_leg_id UUID        REFERENCES shipment.transport_leg (id),
    type             VARCHAR(15) NOT NULL,
    scheduled_date   DATE        NOT NULL,
    route_order      INTEGER,
    status           VARCHAR(15) NOT NULL,
    failure_reason   VARCHAR(50),
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL,
    CONSTRAINT ck_mission_type CHECK (type IN ('PICKUP', 'TRANSFER', 'DELIVERY', 'RETURN')),
    CONSTRAINT ck_mission_status CHECK (status IN ('PLANNED', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'CANCELLED'))
);
CREATE INDEX ix_mission_tenant_day ON dispatch.mission (tenant_id, scheduled_date, status);

CREATE TABLE dispatch.mission_parcel (
    mission_id UUID        NOT NULL REFERENCES dispatch.mission (id),
    parcel_id  UUID        NOT NULL REFERENCES shipment.parcel (id),
    scanned_at TIMESTAMPTZ,
    PRIMARY KEY (mission_id, parcel_id)
);

CREATE TABLE dispatch.driver_assignment (
    id          UUID        PRIMARY KEY,
    mission_id  UUID        NOT NULL REFERENCES dispatch.mission (id),
    driver_id   UUID        NOT NULL REFERENCES driver.driver (id),
    vehicle_id  UUID        REFERENCES fleet.vehicle (id),
    assigned_by UUID        REFERENCES tenant.employee (id),
    assigned_at TIMESTAMPTZ NOT NULL,
    status      VARCHAR(15) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_assignment_status CHECK (status IN ('PROPOSED', 'ACCEPTED', 'DECLINED', 'REVOKED'))
);
-- Une seule affectation active par mission.
CREATE UNIQUE INDEX uq_assignment_active_per_mission ON dispatch.driver_assignment (mission_id)
    WHERE status IN ('PROPOSED', 'ACCEPTED');
-- Détection des conflits chauffeur / véhicule.
CREATE INDEX ix_assignment_active_driver ON dispatch.driver_assignment (driver_id) WHERE status IN ('PROPOSED', 'ACCEPTED');
CREATE INDEX ix_assignment_active_vehicle ON dispatch.driver_assignment (vehicle_id) WHERE status IN ('PROPOSED', 'ACCEPTED');
