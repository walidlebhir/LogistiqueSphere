package org.saas.logisphere.tracking.infrastructure.entity;

public enum TrackingEventType {
    SCAN_PICKUP,
    SCAN_LOAD,
    SCAN_UNLOAD,
    HANDOVER,
    OUT_FOR_DELIVERY,
    DELIVERED,
    FAILED,
    CUSTOMS,
    EXCEPTION,
    GPS_POSITION
}
