-- Module notification : notifications dédupliquées et préférences.
CREATE TABLE notification.notification (
    id                UUID         PRIMARY KEY,
    recipient_user_id UUID         NOT NULL REFERENCES identity.app_user (id),
    tenant_id         UUID,
    channel           VARCHAR(10)  NOT NULL,
    template_code     VARCHAR(60)  NOT NULL,
    payload           JSONB,
    deduplication_key VARCHAR(150) NOT NULL,
    status            VARCHAR(10)  NOT NULL,
    attempts          INTEGER      NOT NULL DEFAULT 0,
    last_error        VARCHAR(500),
    sent_at           TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_notification_dedup UNIQUE (deduplication_key),
    CONSTRAINT ck_notification_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH')),
    CONSTRAINT ck_notification_status CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
);
CREATE INDEX ix_notification_pending ON notification.notification (created_at) WHERE status = 'PENDING';

CREATE TABLE notification.notification_preference (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES identity.app_user (id),
    channel    VARCHAR(10) NOT NULL,
    event_type VARCHAR(60) NOT NULL,
    enabled    BOOLEAN     NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_notification_preference UNIQUE (user_id, channel, event_type),
    CONSTRAINT ck_notification_preference_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH'))
);
