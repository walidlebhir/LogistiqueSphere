-- Module dispatch : planification des missions (US-DSP-02/03/04/10, RG-DSP-02, RG-DSP-06).
--  * agency_id     : agence de rattachement ; un DISPATCHER rattaché à une agence ne voit que ses missions.
--  * label         : libellé libre de la mission / tournée (ex. « Tournée Casablanca Nord »).
--  * window_start / window_end : créneau prévu, utilisé pour refuser deux affectations qui se chevauchent.
--  * cancel_reason : motif obligatoire d'annulation.
ALTER TABLE dispatch.mission ADD COLUMN agency_id UUID;
ALTER TABLE dispatch.mission ADD COLUMN label VARCHAR(200);
ALTER TABLE dispatch.mission ADD COLUMN window_start TIMESTAMPTZ;
ALTER TABLE dispatch.mission ADD COLUMN window_end TIMESTAMPTZ;
ALTER TABLE dispatch.mission ADD COLUMN cancel_reason VARCHAR(200);
ALTER TABLE dispatch.mission ADD CONSTRAINT ck_mission_window
    CHECK (window_start IS NULL OR window_end IS NULL OR window_end > window_start);
ALTER TABLE dispatch.mission ADD CONSTRAINT ck_mission_cancel_reason
    CHECK (status <> 'CANCELLED' OR cancel_reason IS NOT NULL);

-- Affectations : horodatage de la réponse du chauffeur et motif de refus (US-DSP-05).
ALTER TABLE dispatch.driver_assignment ADD COLUMN responded_at TIMESTAMPTZ;
ALTER TABLE dispatch.driver_assignment ADD COLUMN decline_reason VARCHAR(200);

-- Missions d'un chauffeur / d'une agence pour un jour donné.
CREATE INDEX ix_mission_tenant_agency_day ON dispatch.mission (tenant_id, agency_id, scheduled_date);
