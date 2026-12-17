-- Module payment : paiements PSP, remboursements et accusés de réception de webhooks. Aucune donnée de carte.
CREATE TABLE payment.payment (
    id             UUID           PRIMARY KEY,
    booking_id     UUID           NOT NULL REFERENCES booking.booking (id),
    provider       VARCHAR(30)    NOT NULL,
    psp_reference  VARCHAR(100),
    method         VARCHAR(15)    NOT NULL,
    amount         NUMERIC(14, 2) NOT NULL,
    currency       VARCHAR(3)     NOT NULL,
    status         VARCHAR(20)    NOT NULL,
    attempt_number INTEGER        NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL,
    updated_at     TIMESTAMPTZ    NOT NULL,
    authorized_at  TIMESTAMPTZ,
    captured_at    TIMESTAMPTZ,
    version        BIGINT         NOT NULL,
    CONSTRAINT uq_payment_provider_reference UNIQUE (provider, psp_reference),
    CONSTRAINT uq_payment_booking_attempt UNIQUE (booking_id, attempt_number),
    CONSTRAINT ck_payment_amount CHECK (amount > 0),
    CONSTRAINT ck_payment_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_payment_method CHECK (method IN ('CARD', 'BANK_TRANSFER', 'WALLET', 'COD')),
    CONSTRAINT ck_payment_status CHECK (status IN ('PENDING', 'AUTHORIZED', 'CAPTURED', 'FAILED', 'CANCELLED',
        'PARTIALLY_REFUNDED', 'REFUNDED', 'DISPUTED'))
);

CREATE TABLE payment.refund (
    id            UUID           PRIMARY KEY,
    payment_id    UUID           NOT NULL REFERENCES payment.payment (id),
    booking_id    UUID           NOT NULL REFERENCES booking.booking (id),
    amount        NUMERIC(14, 2) NOT NULL,
    currency      VARCHAR(3)     NOT NULL,
    reason        VARCHAR(50),
    psp_reference VARCHAR(100),
    status        VARCHAR(15)    NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL,
    updated_at    TIMESTAMPTZ    NOT NULL,
    completed_at  TIMESTAMPTZ,
    CONSTRAINT uq_refund_psp_reference UNIQUE (psp_reference),
    CONSTRAINT ck_refund_amount CHECK (amount > 0),
    CONSTRAINT ck_refund_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);
CREATE INDEX ix_refund_payment ON payment.refund (payment_id);

CREATE TABLE payment.payment_webhook_receipt (
    id             UUID         PRIMARY KEY,
    provider       VARCHAR(30)  NOT NULL,
    event_id       VARCHAR(100) NOT NULL,
    event_type     VARCHAR(60)  NOT NULL,
    payload_sha256 VARCHAR(64)  NOT NULL,
    received_at    TIMESTAMPTZ  NOT NULL,
    processed_at   TIMESTAMPTZ,
    CONSTRAINT uq_webhook_provider_event UNIQUE (provider, event_id)
);
