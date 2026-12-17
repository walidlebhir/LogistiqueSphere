-- Module shipment : traitement des incidents par le dispatcher / l'admin (US-DSP-09).
--  * resolution_note : commentaire obligatoire à la résolution.
--  * escalated_at    : date d'escalade à l'administrateur.
ALTER TABLE shipment.incident ADD COLUMN resolution_note TEXT;
ALTER TABLE shipment.incident ADD COLUMN escalated_at TIMESTAMPTZ;
ALTER TABLE shipment.incident ADD CONSTRAINT ck_incident_resolution
    CHECK (status <> 'RESOLVED' OR (resolved_at IS NOT NULL AND resolution_note IS NOT NULL));
CREATE INDEX ix_incident_tenant_created ON shipment.incident (tenant_id, created_at DESC);
