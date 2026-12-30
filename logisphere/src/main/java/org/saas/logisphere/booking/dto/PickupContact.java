package org.saas.logisphere.booking.dto;

public record PickupContact(String contactName, String contactPhone, String line1, String line2,
        String city, String postalCode, String countryCode) {}
