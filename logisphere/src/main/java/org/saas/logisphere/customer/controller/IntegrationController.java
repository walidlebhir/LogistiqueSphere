package org.saas.logisphere.customer.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.saas.logisphere.customer.dto.ApiKeyPrincipal;
import org.saas.logisphere.customer.dto.ApiShipmentRequest;
import org.saas.logisphere.customer.dto.ShipmentRequestView;
import org.saas.logisphere.customer.service.ShipmentImportService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;

/**
 * API publique des clients professionnels (US-B2B-08), sous {@code /api/v1/integration}, authentifiée par
 * l'en-tête {@code X-Api-Key} (pas de JWT). Une clé n'agit que pour son organisation (RG-B2B-04) ; ses droits
 * ({@code bookings:write}, {@code tracking:read}) sont vérifiés dans le service.
 * Erreurs : 401 {@code INVALID_API_KEY}, 403 {@code API_SCOPE_MISSING}, 429 {@code RATE_LIMITED} + {@code Retry-After},
 * 409 {@code DUPLICATE_ORDER_REFERENCE}, 422 {@code IDEMPOTENCY_KEY_REQUIRED} / {@code IDEMPOTENCY_KEY_REUSED}.
 */
@RestController
@RequestMapping("/api/v1/integration")
class IntegrationController {

    private final ShipmentImportService imports;

    IntegrationController(ShipmentImportService imports) {
        this.imports = imports;
    }

    @Operation(summary = "Vérifier une clé d'API", description = "Renvoie l'organisation et les droits de la clé.")
    @GetMapping("/me")
    Map<String, Object> me(@AuthenticationPrincipal ApiKeyPrincipal caller) {
        return Map.of("keyId", caller.keyId(), "organizationId", caller.organizationId(),
                "scopes", Set.copyOf(caller.scopes()));
    }

    @Operation(summary = "Créer une demande d'expédition",
            description = "Droit bookings:write. En-tête Idempotency-Key obligatoire : rejouer la même clé renvoie "
                    + "la demande initiale (200) ; une nouvelle demande renvoie 201.")
    @PostMapping("/shipment-requests")
    ResponseEntity<ShipmentRequestView> create(@AuthenticationPrincipal ApiKeyPrincipal caller,
                                               @RequestHeader(name = "Idempotency-Key", required = false) String key,
                                               @Valid @RequestBody ApiShipmentRequest body) {
        var result = imports.createFromApi(caller, key, body);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.request());
    }

    @Operation(summary = "Lire une demande par référence commande", description = "Droit tracking:read.")
    @GetMapping("/shipment-requests/{orderReference}")
    ShipmentRequestView get(@AuthenticationPrincipal ApiKeyPrincipal caller, @PathVariable String orderReference) {
        return imports.findForApi(caller, orderReference);
    }
}
