ALTER TABLE marketplace.service_offer ADD COLUMN max_delivery_attempts INTEGER CHECK (max_delivery_attempts >= 1);
ALTER TABLE shipment.shipment ADD COLUMN max_delivery_attempts INTEGER NOT NULL DEFAULT 3 CHECK (max_delivery_attempts >= 1);
ALTER TABLE dispatch.mission ADD COLUMN retry_of_mission_id UUID REFERENCES dispatch.mission(id);
ALTER TABLE notification.delivery_notice DROP CONSTRAINT delivery_notice_shipment_id_template_code_key;
CREATE INDEX ix_delivery_failure_queue ON dispatch.mission(tenant_id, agency_id, delivery_failed_at DESC) WHERE delivery_failed_at IS NOT NULL;
