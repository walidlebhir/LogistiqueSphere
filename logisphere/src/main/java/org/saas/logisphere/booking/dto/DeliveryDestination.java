package org.saas.logisphere.booking.dto;
import java.math.BigDecimal;
import java.util.UUID;
public record DeliveryDestination(UUID addressId, String phone, BigDecimal latitude, BigDecimal longitude) {}
