-- Module customer : espace client professionnel (B2B), spécification 03_client_professionnel_b2b.md.
--   * type d'activité de l'organisation (entreprise, e-commerçant, agent import/export, transitaire…) ;
--   * statut d'appartenance d'un membre (US-B2B-02 : un membre retiré perd l'accès, ses réservations restent) ;
--   * carnet de destinataires dédupliqué (US-B2B-03, clé nom + téléphone + adresse normalisée) ;
--   * lots d'import CSV et demandes d'expédition idempotentes par référence commande (US-B2B-04 CA5, US-B2B-08) ;
--   * clés d'API de l'organisation, stockées hachées (US-B2B-07, RG-B2B-04/05).

-- 1. Organisation : type d'activité (choisi à l'inscription, modifiable par l'OWNER).
ALTER TABLE customer.customer_organization
    ADD COLUMN business_type VARCHAR(30) NOT NULL DEFAULT 'COMPANY',
    ADD CONSTRAINT ck_customer_organization_business_type CHECK (business_type IN
        ('COMPANY', 'ECOMMERCE', 'IMPORT_EXPORT_AGENT', 'FREIGHT_FORWARDER', 'INDUSTRIAL', 'OTHER'));

-- 2. Appartenance : un membre retiré reste en base (ses réservations y font référence) mais n'a plus accès.
ALTER TABLE customer.customer
    ADD COLUMN membership_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN removed_at        TIMESTAMPTZ,
    ADD CONSTRAINT ck_customer_membership_status CHECK (membership_status IN ('ACTIVE', 'REMOVED'));

-- 3. Carnet de destinataires : clé de déduplication et archivage (une adresse référencée n'est jamais supprimée).
ALTER TABLE customer.address
    ADD COLUMN dedup_key   VARCHAR(64),
    ADD COLUMN archived_at TIMESTAMPTZ;
CREATE INDEX ix_address_organization ON customer.address (organization_id);
CREATE UNIQUE INDEX uq_address_organization_dedup ON customer.address (organization_id, dedup_key)
    WHERE dedup_key IS NOT NULL AND archived_at IS NULL;

-- 4. Lots d'import d'expéditions (CSV ou API). Les erreurs ligne/colonne/motif sont conservées pour le rapport.
CREATE TABLE customer.shipment_import_batch (
    id                     UUID         PRIMARY KEY,
    organization_id        UUID         NOT NULL REFERENCES customer.customer_organization (id),
    created_by_customer_id UUID         REFERENCES customer.customer (id),
    source                 VARCHAR(10)  NOT NULL,
    file_name              VARCHAR(255),
    carrier_strategy       VARCHAR(20)  NOT NULL,
    carrier_tenant_id      UUID,
    total_rows             INTEGER      NOT NULL,
    created_rows           INTEGER      NOT NULL,
    duplicate_rows         INTEGER      NOT NULL,
    error_rows             INTEGER      NOT NULL,
    status                 VARCHAR(20)  NOT NULL,
    errors                 JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_shipment_import_batch_source CHECK (source IN ('CSV', 'API')),
    CONSTRAINT ck_shipment_import_batch_strategy CHECK (carrier_strategy IN ('CHEAPEST', 'FIXED_CARRIER')),
    CONSTRAINT ck_shipment_import_batch_carrier CHECK (
        (carrier_strategy = 'FIXED_CARRIER') = (carrier_tenant_id IS NOT NULL)),
    CONSTRAINT ck_shipment_import_batch_status CHECK (status IN ('VALIDATED', 'PARTIALLY_VALIDATED', 'REJECTED')),
    CONSTRAINT ck_shipment_import_batch_counts CHECK (
        total_rows >= 0 AND created_rows >= 0 AND duplicate_rows >= 0 AND error_rows >= 0)
);
CREATE INDEX ix_shipment_import_batch_organization ON customer.shipment_import_batch (organization_id, created_at);

-- 5. Demandes d'expédition validées, en attente de réservation auprès d'un transporteur.
--    Idempotence : une référence commande est unique par organisation (réimport sans doublon, CA5),
--    et une clé Idempotency-Key d'appel API aussi.
CREATE TABLE customer.shipment_request (
    id                     UUID          PRIMARY KEY,
    organization_id        UUID          NOT NULL REFERENCES customer.customer_organization (id),
    batch_id               UUID          REFERENCES customer.shipment_import_batch (id),
    created_by_customer_id UUID          REFERENCES customer.customer (id),
    api_key_id             UUID,
    source                 VARCHAR(10)   NOT NULL,
    order_reference        VARCHAR(100)  NOT NULL,
    idempotency_key        VARCHAR(100),
    recipient_name         VARCHAR(150)  NOT NULL,
    recipient_phone        VARCHAR(30)   NOT NULL,
    address_line1          VARCHAR(255)  NOT NULL,
    city                   VARCHAR(100)  NOT NULL,
    postal_code            VARCHAR(20),
    country_code           VARCHAR(2)    NOT NULL,
    weight_kg              NUMERIC(10, 3) NOT NULL,
    length_cm              NUMERIC(8, 2),
    width_cm               NUMERIC(8, 2),
    height_cm              NUMERIC(8, 2),
    contents               VARCHAR(255)  NOT NULL,
    declared_value         NUMERIC(14, 2),
    cod_amount             NUMERIC(14, 2),
    currency               VARCHAR(3)    NOT NULL,
    carrier_strategy       VARCHAR(20)   NOT NULL,
    carrier_tenant_id      UUID,
    status                 VARCHAR(20)   NOT NULL,
    booking_id             UUID,
    cancelled_at           TIMESTAMPTZ,
    created_at             TIMESTAMPTZ   NOT NULL,
    updated_at             TIMESTAMPTZ   NOT NULL,
    version                BIGINT        NOT NULL,
    CONSTRAINT uq_shipment_request_order_reference UNIQUE (organization_id, order_reference),
    CONSTRAINT ck_shipment_request_source CHECK (source IN ('CSV', 'API')),
    CONSTRAINT ck_shipment_request_status CHECK (status IN ('READY', 'BOOKED', 'CANCELLED')),
    CONSTRAINT ck_shipment_request_strategy CHECK (carrier_strategy IN ('CHEAPEST', 'FIXED_CARRIER')),
    CONSTRAINT ck_shipment_request_country CHECK (country_code ~ '^[A-Z]{2}$'),
    CONSTRAINT ck_shipment_request_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_shipment_request_weight CHECK (weight_kg > 0),
    CONSTRAINT ck_shipment_request_amounts CHECK (
        (declared_value IS NULL OR declared_value >= 0) AND (cod_amount IS NULL OR cod_amount >= 0))
);
CREATE UNIQUE INDEX uq_shipment_request_idempotency ON customer.shipment_request (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX ix_shipment_request_organization ON customer.shipment_request (organization_id, created_at);
CREATE INDEX ix_shipment_request_batch ON customer.shipment_request (batch_id);

-- 6. Clés d'API : seule l'empreinte SHA-256 est stockée ; le préfixe sert à reconnaître la clé dans l'interface.
CREATE TABLE customer.api_key (
    id                     UUID         PRIMARY KEY,
    organization_id        UUID         NOT NULL REFERENCES customer.customer_organization (id),
    created_by_customer_id UUID         NOT NULL REFERENCES customer.customer (id),
    name                   VARCHAR(100) NOT NULL,
    key_prefix             VARCHAR(20)  NOT NULL,
    key_hash               VARCHAR(64)  NOT NULL,
    scopes                 JSONB        NOT NULL,
    rate_limit_per_minute  INTEGER      NOT NULL,
    expires_at             TIMESTAMPTZ,
    revoked_at             TIMESTAMPTZ,
    last_used_at           TIMESTAMPTZ,
    call_count             BIGINT       NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_api_key_hash UNIQUE (key_hash),
    CONSTRAINT ck_api_key_rate_limit CHECK (rate_limit_per_minute BETWEEN 1 AND 6000)
);
CREATE INDEX ix_api_key_organization ON customer.api_key (organization_id);
