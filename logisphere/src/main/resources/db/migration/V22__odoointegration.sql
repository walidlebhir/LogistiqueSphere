-- Module odoointegration : outbox / inbox transactionnelles et correspondances d'identifiants.
CREATE TABLE odoointegration.outbox_event (
    id              UUID         PRIMARY KEY,
    aggregate_type  VARCHAR(50)  NOT NULL,
    aggregate_id    UUID         NOT NULL,
    event_type      VARCHAR(50)  NOT NULL,
    event_version   INTEGER      NOT NULL,
    payload         JSONB        NOT NULL,
    status          VARCHAR(15)  NOT NULL,
    attempts        INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ  NOT NULL,
    last_error      VARCHAR(500),
    created_at      TIMESTAMPTZ  NOT NULL,
    sent_at         TIMESTAMPTZ,
    CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'DEAD'))
);
-- File d'envoi : événements à (ré)essayer.
CREATE INDEX ix_outbox_due ON odoointegration.outbox_event (next_attempt_at) WHERE status IN ('PENDING', 'FAILED');

CREATE TABLE odoointegration.inbox_message (
    id             UUID         PRIMARY KEY,
    source         VARCHAR(30)  NOT NULL,
    message_id     VARCHAR(100) NOT NULL,
    message_type   VARCHAR(60)  NOT NULL,
    correlation_id VARCHAR(64),
    received_at    TIMESTAMPTZ  NOT NULL,
    processed_at   TIMESTAMPTZ,
    CONSTRAINT uq_inbox_source_message UNIQUE (source, message_id)
);

CREATE TABLE odoointegration.external_id_mapping (
    id             UUID        PRIMARY KEY,
    local_type     VARCHAR(50) NOT NULL,
    local_id       UUID        NOT NULL,
    odoo_model     VARCHAR(80) NOT NULL,
    odoo_id        VARCHAR(50) NOT NULL,
    last_synced_at TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_mapping_local UNIQUE (local_type, local_id),
    CONSTRAINT uq_mapping_odoo UNIQUE (odoo_model, odoo_id)
);
