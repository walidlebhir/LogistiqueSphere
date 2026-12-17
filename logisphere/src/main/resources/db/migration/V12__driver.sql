-- Module driver : chauffeurs (employés du tenant).
CREATE TABLE driver.driver (
    id                 UUID        PRIMARY KEY,
    tenant_id          UUID        NOT NULL REFERENCES tenant.tenant (id),
    employee_id        UUID        NOT NULL REFERENCES tenant.employee (id),
    license_number     VARCHAR(50),
    license_category   VARCHAR(20),
    license_expiry     DATE,
    current_vehicle_id UUID,
    availability       VARCHAR(20) NOT NULL,
    skills             JSONB,
    created_at         TIMESTAMPTZ NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL,
    version            BIGINT      NOT NULL,
    CONSTRAINT uq_driver_employee UNIQUE (employee_id),
    CONSTRAINT ck_driver_availability CHECK (availability IN ('OFF_DUTY', 'AVAILABLE', 'ON_MISSION'))
);
CREATE INDEX ix_driver_tenant_availability ON driver.driver (tenant_id, availability);
