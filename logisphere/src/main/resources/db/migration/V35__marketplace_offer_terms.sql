-- Module marketplace : conditions commerciales des offres de service (spec 05 US-COM-02/03, US-ADM-06,
-- spec 12 US-LFA-05).
--   * mode d'acceptation des demandes (AUTO : confirmée à la création si la zone est couverte ; MANUAL : file
--     du commercial) et délai de réponse (SLA, refus automatique à l'échéance) ;
--   * plafond du contre-remboursement (RG-B2B-03) et devise des montants de l'offre ;
--   * motif de refus de la validation LogiFlow (l'offre revient en DRAFT).
ALTER TABLE marketplace.service_offer
    ADD COLUMN acceptance_mode    VARCHAR(10)    NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN response_sla_hours INTEGER        NOT NULL DEFAULT 24,
    ADD COLUMN cod_max_amount     NUMERIC(14, 2),
    ADD COLUMN currency           VARCHAR(3)     NOT NULL DEFAULT 'MAD',
    ADD COLUMN rejection_reason   TEXT,
    ADD CONSTRAINT ck_offer_acceptance_mode CHECK (acceptance_mode IN ('AUTO', 'MANUAL')),
    ADD CONSTRAINT ck_offer_response_sla CHECK (response_sla_hours BETWEEN 1 AND 168),
    ADD CONSTRAINT ck_offer_currency CHECK (currency ~ '^[A-Z]{3}$'),
    ADD CONSTRAINT ck_offer_cod_max CHECK (cod_max_amount IS NULL OR cod_max_amount >= 0),
    ADD CONSTRAINT ck_offer_limits CHECK ((max_weight_kg IS NULL OR max_weight_kg > 0)
        AND (max_length_cm IS NULL OR max_length_cm > 0));

-- Écran « Mes offres » : toujours filtré par tenant, puis par statut.
CREATE INDEX ix_service_offer_tenant_status ON marketplace.service_offer (tenant_id, status);
DROP INDEX marketplace.ix_service_offer_tenant;
-- Marketplace publique : offres PUBLISHED d'une liste de transporteurs (status = ? AND carrier_id IN (...)).
CREATE INDEX ix_service_offer_status_carrier ON marketplace.service_offer (status, carrier_id);
