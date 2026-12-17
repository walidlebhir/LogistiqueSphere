-- Module externalintegration : webhooks partenaires / e-commerce (références de secrets uniquement).
CREATE TABLE externalintegration.webhook_subscription (
    id          UUID         PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenant.tenant (id),
    target_url  VARCHAR(500) NOT NULL,
    event_types JSONB        NOT NULL,
    secret_ref  VARCHAR(200) NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_webhook_https CHECK (target_url LIKE 'https://%')
);
CREATE INDEX ix_webhook_subscription_tenant ON externalintegration.webhook_subscription (tenant_id) WHERE active;

CREATE TABLE externalintegration.webhook_delivery (
    id                 UUID        PRIMARY KEY,
    subscription_id    UUID        NOT NULL REFERENCES externalintegration.webhook_subscription (id),
    event_id           UUID        NOT NULL,
    event_type         VARCHAR(60) NOT NULL,
    status             VARCHAR(15) NOT NULL,
    attempts           INTEGER     NOT NULL DEFAULT 0,
    last_response_code INTEGER,
    last_attempt_at    TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_webhook_delivery UNIQUE (subscription_id, event_id),
    CONSTRAINT ck_webhook_delivery_status CHECK (status IN ('PENDING', 'DELIVERED', 'FAILED', 'DEAD'))
);
