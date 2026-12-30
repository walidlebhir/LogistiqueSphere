-- US-DSP-01: données figées à la confirmation; les expéditions historiques sans preuve
-- d'admissibilité restent exclues.
ALTER TABLE shipment.shipment
    ADD COLUMN pickup_planning_eligible BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN agency_id UUID,
    ADD COLUMN offer_id UUID,
    ADD COLUMN offer_name VARCHAR(150),
    ADD COLUMN origin_city VARCHAR(100),
    ADD COLUMN destination_city VARCHAR(100),
    ADD COLUMN pickup_slot_start TIMESTAMPTZ,
    ADD COLUMN pickup_slot_end TIMESTAMPTZ;

CREATE INDEX ix_shipment_pickup_planning ON shipment.shipment (tenant_id, created_at, id)
    WHERE pickup_planning_eligible AND status IN ('CREATED', 'READY_FOR_PICKUP');
