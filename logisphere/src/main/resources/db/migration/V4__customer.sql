-- Module customer : clients marketplace, organisations B2B, carnet d'adresses.
CREATE TABLE customer.customer_organization (
    id                 UUID         PRIMARY KEY,
    legal_name         VARCHAR(200) NOT NULL,
    tax_id             VARCHAR(50),
    billing_email      VARCHAR(255),
    billing_address_id UUID,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL
);

CREATE TABLE customer.customer (
    id                UUID        PRIMARY KEY,
    user_id           UUID        NOT NULL REFERENCES identity.app_user (id),
    type              VARCHAR(20) NOT NULL,
    organization_id   UUID        REFERENCES customer.customer_organization (id),
    org_role          VARCHAR(20),
    marketing_consent BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_customer_user UNIQUE (user_id),
    CONSTRAINT ck_customer_type CHECK (type IN ('INDIVIDUAL', 'BUSINESS')),
    CONSTRAINT ck_customer_org_role CHECK (org_role IS NULL OR org_role IN ('OWNER', 'MEMBER')),
    CONSTRAINT ck_customer_business_org CHECK (
        (type = 'INDIVIDUAL' AND organization_id IS NULL AND org_role IS NULL)
        OR (type = 'BUSINESS' AND organization_id IS NOT NULL AND org_role IS NOT NULL))
);
CREATE INDEX ix_customer_organization ON customer.customer (organization_id);

CREATE TABLE customer.address (
    id              UUID         PRIMARY KEY,
    customer_id     UUID         REFERENCES customer.customer (id),
    organization_id UUID         REFERENCES customer.customer_organization (id),
    label           VARCHAR(100),
    contact_name    VARCHAR(150),
    contact_phone   VARCHAR(30),
    line1           VARCHAR(255) NOT NULL,
    line2           VARCHAR(255),
    city            VARCHAR(100) NOT NULL,
    region          VARCHAR(100),
    postal_code     VARCHAR(20),
    country_code    VARCHAR(2)   NOT NULL,
    latitude        NUMERIC(9, 6),
    longitude       NUMERIC(9, 6),
    favorite        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_address_single_owner CHECK ((customer_id IS NULL) <> (organization_id IS NULL)),
    CONSTRAINT ck_address_country CHECK (country_code ~ '^[A-Z]{2}$')
);
CREATE INDEX ix_address_customer ON customer.address (customer_id);

ALTER TABLE customer.customer_organization
    ADD CONSTRAINT fk_customer_organization_billing_address
        FOREIGN KEY (billing_address_id) REFERENCES customer.address (id);
