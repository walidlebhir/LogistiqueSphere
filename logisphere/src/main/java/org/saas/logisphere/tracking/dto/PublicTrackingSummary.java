package org.saas.logisphere.tracking.dto;
import java.time.Instant;
/** Deliberately only three public fields, regardless of event payload or shipment internals. */
public record PublicTrackingSummary(String status, String lastCity, Instant estimatedDeliveryAt) {}
