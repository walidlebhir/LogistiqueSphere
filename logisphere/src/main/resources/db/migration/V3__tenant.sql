-- Module tenant : espaces SaaS des transporteurs et appartenance des employés.
CREATE TABLE tenant.tenant (
    id               UUID         PRIMARY KEY,
    odoo_ref         VARCHAR(50)  NOT NULL,
    name             VARCHAR(200) NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    provisioning_key VARCHAR(100),
    activated_at     TIMESTAMPTZ,
    suspended_at     TIMESTAMPTZ,
    closed_at        TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    version          BIGINT       NOT NULL,
    CONSTRAINT uq_tenant_odoo_ref UNIQUE (odoo_ref),
    CONSTRAINT uq_tenant_provisioning_key UNIQUE (provisioning_key),
    CONSTRAINT ck_tenant_status CHECK (status IN ('DRAFT', 'UNDER_REVIEW', 'APPROVED', 'PROVISIONING', 'ACTIVE', 'SUSPENDED', 'CLOSED'))
);

CREATE TABLE tenant.employee (
    id         UUID        PRIMARY KEY,
    tenant_id  UUID        NOT NULL REFERENCES tenant.tenant (id),
    -- Référence inter-schémas délibérée : l'utilisateur global doit exister.
    user_id    UUID        NOT NULL REFERENCES identity.app_user (id),
    agency_id  UUID,
    role       VARCHAR(30) NOT NULL,
    status     VARCHAR(20) NOT NULL,
    invited_at TIMESTAMPTZ NOT NULL,
    joined_at  TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_employee_tenant_user UNIQUE (tenant_id, user_id),
    CONSTRAINT ck_employee_role CHECK (role IN ('ADMIN', 'SALES', 'DISPATCHER', 'AGENT', 'ACCOUNTANT', 'FLEET_MANAGER', 'DRIVER')),
    CONSTRAINT ck_employee_status CHECK (status IN ('INVITED', 'ACTIVE', 'DISABLED'))
);
CREATE INDEX ix_employee_user ON tenant.employee (user_id);
