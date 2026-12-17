package org.saas.logisphere.customer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.saas.logisphere.customer.service.CustomerService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import java.math.BigDecimal;
import java.util.List;

public record AccountRequest(@NotBlank @Email @Size(max = 255) String email,
                      @NotBlank @Size(min = 10, max = 72) String password,
                      @NotBlank @Size(max = 100) String firstName,
                      @NotBlank @Size(max = 100) String lastName,
                      @Size(max = 30) String phone,
                      @Pattern(regexp = "fr|ar|en") String locale) {
    public AccountData toData() {
        return new AccountData(email, password, firstName, lastName, phone, locale);
    }

    @Override
    public String toString() {
        return "AccountRequest[email=" + email + ", password=***]";
    }
}
