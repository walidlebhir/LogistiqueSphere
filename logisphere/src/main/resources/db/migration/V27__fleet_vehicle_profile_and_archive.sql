-- Module fleet : compléments du véhicule (US-FLT-01, RG-FLT-03).
--  * label     : marque / modèle lisible dans les listes (ex. « Renault Master »).
--  * equipment : équipements, liste JSON (ex. ["TAIL_LIFT","REFRIGERATED"]).
--  * archived_at : un véhicule ayant un historique n'est jamais supprimé, il est archivé (OUT_OF_SERVICE + date).
ALTER TABLE fleet.vehicle ADD COLUMN label VARCHAR(100);
ALTER TABLE fleet.vehicle ADD COLUMN equipment JSONB;
ALTER TABLE fleet.vehicle ADD COLUMN archived_at TIMESTAMPTZ;
-- Un véhicule archivé est forcément hors service.
ALTER TABLE fleet.vehicle ADD CONSTRAINT ck_vehicle_archived_out_of_service
    CHECK (archived_at IS NULL OR status = 'OUT_OF_SERVICE');

-- Alertes documentaires J-30 / J-7 et traitement quotidien d'expiration (US-FLT-04).
CREATE INDEX ix_vehicle_tenant_insurance ON fleet.vehicle (tenant_id, insurance_expiry) WHERE archived_at IS NULL;
CREATE INDEX ix_vehicle_tenant_inspection ON fleet.vehicle (tenant_id, inspection_expiry) WHERE archived_at IS NULL;
