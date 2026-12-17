-- Authentification locale (Spring Boot émet ses propres JWT) et inscription des transporteurs avec validation Odoo.

-- identity.app_user : mot de passe haché (BCrypt), verrouillage temporaire, comptes invités.
ALTER TABLE identity.app_user ALTER COLUMN subject DROP NOT NULL;
ALTER TABLE identity.app_user ADD COLUMN password_hash VARCHAR(100);
ALTER TABLE identity.app_user ADD COLUMN failed_login_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE identity.app_user ADD COLUMN locked_until TIMESTAMPTZ;
ALTER TABLE identity.app_user ADD COLUMN last_login_at TIMESTAMPTZ;
ALTER TABLE identity.app_user DROP CONSTRAINT ck_app_user_status;
ALTER TABLE identity.app_user ADD CONSTRAINT ck_app_user_status
    CHECK (status IN ('INVITED', 'ACTIVE', 'LOCKED', 'DISABLED'));
ALTER TABLE identity.app_user ADD CONSTRAINT ck_app_user_failed_logins CHECK (failed_login_attempts >= 0);
-- Un compte actif doit avoir un mot de passe ; un compte invité n'en a pas encore.
ALTER TABLE identity.app_user ADD CONSTRAINT ck_app_user_password
    CHECK (status = 'INVITED' OR password_hash IS NOT NULL);

-- Jetons de rafraîchissement opaques : seule l'empreinte SHA-256 est stockée. Rotation à chaque usage.
CREATE TABLE identity.refresh_token (
    id          UUID        PRIMARY KEY,
    user_id     UUID        NOT NULL REFERENCES identity.app_user (id),
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    replaced_by UUID,
    created_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX ix_refresh_token_user ON identity.refresh_token (user_id) WHERE revoked_at IS NULL;

-- Jetons à usage unique (activation de compte invité, réinitialisation de mot de passe).
CREATE TABLE identity.one_time_token (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES identity.app_user (id),
    token_hash VARCHAR(64) NOT NULL,
    purpose    VARCHAR(30) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_one_time_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_one_time_token_purpose CHECK (purpose IN ('ACCOUNT_ACTIVATION', 'PASSWORD_RESET'))
);
CREATE INDEX ix_one_time_token_user ON identity.one_time_token (user_id);

-- tenant.tenant : un transporteur s'inscrit (UNDER_REVIEW) avant d'avoir une référence Odoo.
ALTER TABLE tenant.tenant ALTER COLUMN odoo_ref DROP NOT NULL;
ALTER TABLE tenant.tenant ADD COLUMN submitted_at TIMESTAMPTZ;
ALTER TABLE tenant.tenant ADD COLUMN rejection_reason TEXT;
-- Paramètres de l'entreprise, modifiables par l'ADMIN du tenant.
ALTER TABLE tenant.tenant ADD COLUMN default_currency VARCHAR(3) NOT NULL DEFAULT 'MAD';
ALTER TABLE tenant.tenant ADD COLUMN timezone VARCHAR(50) NOT NULL DEFAULT 'Africa/Casablanca';
ALTER TABLE tenant.tenant ADD COLUMN default_locale VARCHAR(10) NOT NULL DEFAULT 'fr';
ALTER TABLE tenant.tenant ADD COLUMN auto_accept_bookings BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tenant.tenant ADD CONSTRAINT ck_tenant_currency CHECK (default_currency ~ '^[A-Z]{3}$');
ALTER TABLE tenant.tenant ADD CONSTRAINT ck_tenant_locale CHECK (default_locale IN ('fr', 'ar', 'en'));
-- Un tenant opérationnel est forcément rattaché à Odoo.
ALTER TABLE tenant.tenant ADD CONSTRAINT ck_tenant_odoo_ref_when_live
    CHECK (status IN ('DRAFT', 'UNDER_REVIEW') OR odoo_ref IS NOT NULL);
