-- Module driver : alerte J-30 sur le permis (US-FLT-06) et contrôle de catégorie (RG-FLT-02).
-- license_category contient une ou plusieurs catégories séparées par des virgules (ex. « B,C »).
ALTER TABLE driver.driver ADD CONSTRAINT ck_driver_license_category
    CHECK (license_category IS NULL OR license_category ~ '^(A|B|C|CE|D)(,(A|B|C|CE|D))*$');
CREATE INDEX ix_driver_tenant_license_expiry ON driver.driver (tenant_id, license_expiry);
