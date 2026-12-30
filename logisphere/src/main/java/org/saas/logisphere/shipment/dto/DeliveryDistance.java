package org.saas.logisphere.shipment.dto;
/** WGS84 great-circle distance in metres. */
public final class DeliveryDistance {
    private DeliveryDistance() {}
    public static double meters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2-lat1), dLon = Math.toRadians(lon2-lon1);
        double h = Math.pow(Math.sin(dLat/2),2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon/2),2);
        return 6371000 * 2 * Math.asin(Math.sqrt(Math.min(1, h)));
    }
}
