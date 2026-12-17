-- Provisioning piloté par Odoo (spéc. 12, US-LFA-08) : motif de la suspension décidée par l'exploitant.
-- NULL tant que le tenant n'a jamais été suspendu ou après sa réactivation.
ALTER TABLE tenant.tenant ADD COLUMN suspension_reason VARCHAR(30);
ALTER TABLE tenant.tenant ADD CONSTRAINT ck_tenant_suspension_reason
    CHECK (suspension_reason IS NULL OR suspension_reason IN ('UNPAID', 'NON_COMPLIANCE', 'SANCTION', 'OTHER'));
