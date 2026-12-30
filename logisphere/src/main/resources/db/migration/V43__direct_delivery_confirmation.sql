ALTER TABLE dispatch.mission ADD COLUMN delivery_departed_at TIMESTAMPTZ;
ALTER TABLE document.pickup_proof DROP CONSTRAINT pickup_proof_kind_check;
ALTER TABLE document.pickup_proof ADD CHECK (kind IN ('RECOVERY_SIGNATURE','RECOVERY_PHOTO','DAMAGE_PHOTO','DELIVERY_SIGNATURE'));
ALTER TABLE shipment.proof_of_delivery ADD COLUMN signature_document_id UUID REFERENCES document.document_metadata(id);
ALTER TABLE shipment.proof_of_delivery ADD COLUMN location_justification VARCHAR(500);
ALTER TABLE shipment.proof_of_delivery ADD COLUMN distance_meters DOUBLE PRECISION;
CREATE UNIQUE INDEX uq_delivery_departure ON tracking.tracking_event(mission_id) WHERE event_type='OUT_FOR_DELIVERY' AND payload ? 'deliveryCommandVersion';
CREATE UNIQUE INDEX uq_delivery_confirmation ON tracking.tracking_event(mission_id) WHERE event_type='DELIVERED' AND payload ? 'deliveryCommandVersion';
-- Durable recipient notification requests, including guest recipients (no user account required).
CREATE TABLE notification.delivery_notice (
    tracking_event_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    recipient_address_id UUID NOT NULL,
    recipient_phone VARCHAR(80),
    tracking_number VARCHAR(100) NOT NULL,
    template_code VARCHAR(30) NOT NULL CHECK (template_code IN ('OUT_FOR_DELIVERY','DELIVERED')),
    status VARCHAR(24) NOT NULL CHECK (status IN ('PENDING','MISSING_CONTACT','SENT')),
    occurred_at TIMESTAMPTZ NOT NULL,
    UNIQUE (shipment_id, template_code)
);
