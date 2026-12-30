package org.saas.logisphere.tracking.dto;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
public record DeliveryDepartureRequest(@NotNull Instant occurredAt) {}
