ALTER TABLE dispatch.mission ADD COLUMN delivery_failed_at TIMESTAMPTZ;
ALTER TABLE dispatch.mission ADD COLUMN delivery_failure_comment VARCHAR(500);
ALTER TABLE dispatch.mission ADD COLUMN delivery_failure_photo_id UUID REFERENCES document.document_metadata(id);
ALTER TABLE document.pickup_proof DROP CONSTRAINT pickup_proof_kind_check;
ALTER TABLE document.pickup_proof ADD CHECK (kind IN ('RECOVERY_SIGNATURE','RECOVERY_PHOTO','DAMAGE_PHOTO','DELIVERY_SIGNATURE','DELIVERY_FAILURE_PHOTO'));
CREATE UNIQUE INDEX uq_delivery_failure ON tracking.tracking_event(mission_id) WHERE event_type='FAILED' AND payload ? 'deliveryCommandVersion';
