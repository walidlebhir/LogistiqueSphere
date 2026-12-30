-- Only one successful load command per direct-delivery mission (legacy tracking remains untouched).
CREATE UNIQUE INDEX uq_tracking_direct_delivery_load ON tracking.tracking_event(mission_id)
    WHERE event_type = 'SCAN_LOAD' AND payload ? 'deliveryLoadVersion';
