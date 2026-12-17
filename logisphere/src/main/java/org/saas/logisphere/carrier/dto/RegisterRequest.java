package org.saas.logisphere.carrier.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.carrier.service.CarrierService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

public record RegisterRequest(@NotBlank @Email @Size(max = 255) String email,
                       @NotBlank @Size(min = 10, max = 72) String password,
                       @NotBlank @Size(max = 100) String firstName,
                       @NotBlank @Size(max = 100) String lastName,
                       @Size(max = 30) String phone,
                       @Pattern(regexp = "fr|ar|en") String locale,
                       @NotBlank @Size(max = 200) String legalName,
                       @Size(max = 200) String displayName) {
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", legalName=" + legalName + ", password=***]";
    }
}
