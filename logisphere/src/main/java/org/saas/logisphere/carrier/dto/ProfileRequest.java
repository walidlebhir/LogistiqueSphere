package org.saas.logisphere.carrier.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ProfileRequest(@NotBlank @Size(max = 200) String displayName,
                      @Size(max = 5000) String description,
                      @Size(max = 500) @Pattern(regexp = "https://.+") String logoUrl,
                      @Email @Size(max = 255) String publicEmail,
                      @Size(max = 30) String publicPhone,
                      @Size(max = 21) List<@Valid OpeningSlot> openingHours,
                      @Size(max = 20000) String terms) {
}
