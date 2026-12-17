-- Module marketplace : offres de service des transporteurs.
CREATE TABLE marketplace.service_offer (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenant.tenant (id),
    carrier_id         UUID         NOT NULL,
    name               VARCHAR(150) NOT NULL,
    service_type       VARCHAR(20)  NOT NULL,
    transport_mode     VARCHAR(10)  NOT NULL,
    scope              VARCHAR(15)  NOT NULL,
    max_weight_kg      NUMERIC(10, 3),
    max_length_cm      NUMERIC(8, 2),
    home_pickup        BOOLEAN      NOT NULL DEFAULT FALSE,
    relay_dropoff      BOOLEAN      NOT NULL DEFAULT FALSE,
    cod_allowed        BOOLEAN      NOT NULL DEFAULT FALSE,
    estimated_days_min INTEGER,
    estimated_days_max INTEGER,
    status             VARCHAR(20)  NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    version            BIGINT       NOT NULL,
    CONSTRAINT ck_offer_service_type CHECK (service_type IN ('EXPRESS', 'STANDARD', 'PICKUP', 'RELAY', 'FREIGHT', 'SPECIALIZED')),
    CONSTRAINT ck_offer_transport_mode CHECK (transport_mode IN ('ROAD', 'AIR', 'SEA')),
    CONSTRAINT ck_offer_scope CHECK (scope IN ('NATIONAL', 'INTERNATIONAL')),
    CONSTRAINT ck_offer_status CHECK (status IN ('DRAFT', 'PENDING_VALIDATION', 'PUBLISHED', 'SUSPENDED')),
    CONSTRAINT ck_offer_days CHECK (estimated_days_min IS NULL OR estimated_days_max IS NULL OR estimated_days_min <= estimated_days_max)
);
-- Recherche marketplace : offres publiées par portée.
CREATE INDEX ix_service_offer_status_scope ON marketplace.service_offer (status, scope);
CREATE INDEX ix_service_offer_tenant ON marketplace.service_offer (tenant_id);
