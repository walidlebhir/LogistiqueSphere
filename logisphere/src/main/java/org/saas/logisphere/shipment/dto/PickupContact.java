package org.saas.logisphere.shipment.dto;

/** Only the sender contact and pickup address needed during execution. */
public record PickupContact(String contactName, String contactPhone, String line1, String line2,
        String city, String postalCode, String countryCode) {}
