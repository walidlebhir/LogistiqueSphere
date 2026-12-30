-- US-DSP-01 ticket 02 : type de service figé à confirmation, ordre de priorité.
-- Le ticket 01 ne rendait admissibles que les offres STANDARD. Ne pas déduire le type
-- des expéditions non admissibles ni réactiver d'anciennes expéditions sans preuve.
ALTER TABLE shipment.shipment ADD COLUMN pickup_service_type VARCHAR(20);
UPDATE shipment.shipment SET pickup_service_type = 'STANDARD' WHERE pickup_planning_eligible;
ALTER TABLE shipment.shipment ADD CONSTRAINT ck_shipment_pickup_service_type
    CHECK ((pickup_service_type IS NULL OR pickup_service_type IN ('STANDARD', 'EXPRESS'))
        AND (NOT pickup_planning_eligible OR pickup_service_type IS NOT NULL));

DROP INDEX shipment.ix_shipment_pickup_planning;
CREATE INDEX ix_shipment_pickup_planning ON shipment.shipment
    (tenant_id, (CASE WHEN pickup_service_type = 'EXPRESS' THEN 0 ELSE 1 END), created_at, id)
    WHERE pickup_planning_eligible AND status IN ('CREATED', 'READY_FOR_PICKUP');
