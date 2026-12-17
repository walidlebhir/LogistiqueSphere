-- Module subscription : droits synchronisés depuis Odoo et compteurs de quotas.
CREATE TABLE subscription.subscription_entitlement (
    id                    UUID        PRIMARY KEY,
    tenant_id             UUID        NOT NULL REFERENCES tenant.tenant (id),
    odoo_subscription_ref VARCHAR(50),
    plan_code             VARCHAR(30) NOT NULL,
    entitlement_version   INTEGER     NOT NULL,
    features              JSONB       NOT NULL,
    quotas                JSONB       NOT NULL,
    valid_from            TIMESTAMPTZ NOT NULL,
    valid_to              TIMESTAMPTZ,
    grace_until           TIMESTAMPTZ,
    status                VARCHAR(15) NOT NULL,
    last_synced_at        TIMESTAMPTZ NOT NULL,
    created_at            TIMESTAMPTZ NOT NULL,
    updated_at            TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_entitlement_tenant_version UNIQUE (tenant_id, entitlement_version),
    CONSTRAINT ck_entitlement_status CHECK (status IN ('TRIAL', 'ACTIVE', 'PAST_DUE', 'SUSPENDED', 'CANCELLED'))
);

CREATE TABLE subscription.usage_counter (
    id           UUID        PRIMARY KEY,
    tenant_id    UUID        NOT NULL REFERENCES tenant.tenant (id),
    metric       VARCHAR(20) NOT NULL,
    period_start DATE        NOT NULL,
    period_end   DATE        NOT NULL,
    used_value   BIGINT      NOT NULL DEFAULT 0,
    limit_value  BIGINT,
    created_at   TIMESTAMPTZ NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_usage_counter_period UNIQUE (tenant_id, metric, period_start),
    CONSTRAINT ck_usage_counter_metric CHECK (metric IN ('USERS', 'VEHICLES', 'SHIPMENTS', 'API_CALLS', 'AI_TOKENS')),
    CONSTRAINT ck_usage_counter_period CHECK (period_end >= period_start),
    -- La limite peut baisser sous la consommation (changement de plan) : le blocage se fait à la consommation.
    CONSTRAINT ck_usage_counter_used CHECK (used_value >= 0 AND (limit_value IS NULL OR limit_value >= 0))
);
