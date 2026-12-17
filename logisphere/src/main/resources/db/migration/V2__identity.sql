-- Module identity : comptes globaux liés au fournisseur OIDC (aucun mot de passe stocké).
CREATE TABLE identity.app_user (
    id                UUID         PRIMARY KEY,
    subject           VARCHAR(255) NOT NULL,
    email             VARCHAR(255) NOT NULL,
    phone             VARCHAR(30),
    first_name        VARCHAR(100),
    last_name         VARCHAR(100),
    locale            VARCHAR(10)  NOT NULL DEFAULT 'fr',
    mfa_enabled       BOOLEAN      NOT NULL DEFAULT FALSE,
    email_verified_at TIMESTAMPTZ,
    phone_verified_at TIMESTAMPTZ,
    status            VARCHAR(20)  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_app_user_subject UNIQUE (subject),
    CONSTRAINT uq_app_user_email UNIQUE (email),
    CONSTRAINT uq_app_user_phone UNIQUE (phone),
    CONSTRAINT ck_app_user_email_lower CHECK (email = lower(email)),
    CONSTRAINT ck_app_user_locale CHECK (locale IN ('fr', 'ar', 'en')),
    CONSTRAINT ck_app_user_status CHECK (status IN ('ACTIVE', 'LOCKED', 'DISABLED'))
);
