package org.saas.logisphere.customer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/**
 * Corps de {@code POST /api/v1/customers/me/organization/api-keys} (OWNER).
 *
 * @param scopes             droits parmi {@code quotes:read}, {@code bookings:write}, {@code tracking:read}
 * @param expiresAt          expiration (UTC, facultative, dans le futur)
 * @param rateLimitPerMinute appels autorisés par minute (60 par défaut)
 */
public record CreateApiKeyRequest(@NotBlank @Size(max = 100) String name,
                                  @NotEmpty @Size(max = 3)
                                  List<@Pattern(regexp = "quotes:read|bookings:write|tracking:read") String> scopes,
                                  Instant expiresAt,
                                  @Min(1) @Max(6000) Integer rateLimitPerMinute) {
}
