package org.saas.logisphere.shipment.dto;
import java.util.UUID;
/** No location, proof, signature, or recipient data in this projection. */
public record BusinessShipmentStatus(UUID bookingId, String shipmentStatus) {}
