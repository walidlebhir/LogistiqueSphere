-- Module carrier : profil public, sites (agences, hubs) et zones de couverture.
CREATE TABLE carrier.carrier (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenant.tenant (id),
    legal_name         VARCHAR(200) NOT NULL,
    display_name       VARCHAR(200) NOT NULL,
    logo_url           TEXT,
    description        TEXT,
    public_email       VARCHAR(255),
    public_phone       VARCHAR(30),
    opening_hours      JSONB,
    terms              TEXT,
    rating_avg         NUMERIC(3, 2),
    rating_count       INTEGER      NOT NULL DEFAULT 0,
    marketplace_status VARCHAR(20)  NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_carrier_tenant UNIQUE (tenant_id),
    CONSTRAINT ck_carrier_rating CHECK (rating_avg IS NULL OR rating_avg BETWEEN 1 AND 5),
    CONSTRAINT ck_carrier_marketplace_status CHECK (marketplace_status IN ('HIDDEN', 'PENDING_VALIDATION', 'PUBLISHED', 'BLOCKED'))
);
CREATE INDEX ix_carrier_marketplace_status ON carrier.carrier (marketplace_status);

CREATE TABLE carrier.agency (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID         NOT NULL REFERENCES tenant.tenant (id),
    name         VARCHAR(150) NOT NULL,
    code         VARCHAR(30)  NOT NULL,
    line1        VARCHAR(255) NOT NULL,
    line2        VARCHAR(255),
    city         VARCHAR(100) NOT NULL,
    region       VARCHAR(100),
    postal_code  VARCHAR(20),
    country_code VARCHAR(2)   NOT NULL,
    latitude     NUMERIC(9, 6),
    longitude    NUMERIC(9, 6),
    relay_point  BOOLEAN      NOT NULL DEFAULT FALSE,
    status       VARCHAR(20)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_agency_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT ck_agency_status CHECK (status IN ('ACTIVE', 'CLOSED'))
);

CREATE TABLE carrier.hub (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID         NOT NULL REFERENCES tenant.tenant (id),
    name         VARCHAR(150) NOT NULL,
    code         VARCHAR(30)  NOT NULL,
    line1        VARCHAR(255) NOT NULL,
    line2        VARCHAR(255),
    city         VARCHAR(100) NOT NULL,
    region       VARCHAR(100),
    postal_code  VARCHAR(20),
    country_code VARCHAR(2)   NOT NULL,
    latitude     NUMERIC(9, 6),
    longitude    NUMERIC(9, 6),
    capacity_m3  NUMERIC(10, 2),
    status       VARCHAR(20)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_hub_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT ck_hub_status CHECK (status IN ('ACTIVE', 'CLOSED'))
);

CREATE TABLE carrier.coverage_zone (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID         NOT NULL REFERENCES tenant.tenant (id),
    name         VARCHAR(100) NOT NULL,
    country_code VARCHAR(2)   NOT NULL,
    region       VARCHAR(100),
    city         VARCHAR(100),
    postal_codes JSONB,
    excluded     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_coverage_zone_tenant ON carrier.coverage_zone (tenant_id);
CREATE INDEX ix_coverage_zone_country_city ON carrier.coverage_zone (country_code, city);
