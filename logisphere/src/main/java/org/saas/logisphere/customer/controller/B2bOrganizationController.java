package org.saas.logisphere.customer.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.saas.logisphere.customer.dto.ManualShipmentRequest;
import org.saas.logisphere.customer.dto.AddressView;
import org.saas.logisphere.customer.dto.ApiKeyView;
import org.saas.logisphere.customer.dto.B2bDashboardView;
import org.saas.logisphere.customer.dto.CodLineView;
import org.saas.logisphere.customer.dto.CreateApiKeyRequest;
import org.saas.logisphere.customer.dto.CreatedApiKey;
import org.saas.logisphere.customer.dto.CsvUploadRequest;
import org.saas.logisphere.customer.dto.RecipientImportReport;
import org.saas.logisphere.customer.dto.RecipientRequest;
import org.saas.logisphere.customer.dto.ShipmentImportBatchView;
import org.saas.logisphere.customer.dto.ShipmentImportRequest;
import org.saas.logisphere.customer.dto.ShipmentRequestView;
import org.saas.logisphere.customer.service.ManualShipmentService;
import org.saas.logisphere.customer.service.ApiKeyService;
import org.saas.logisphere.customer.service.B2bDashboardService;
import org.saas.logisphere.customer.service.RecipientService;
import org.saas.logisphere.customer.service.ShipmentImportService;
import org.saas.logisphere.shared.web.CurrentUser;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Espace client professionnel (spec 03), sous {@code /api/v1/customers/me/organization}. JWT obligatoire.
 * <p>
 * Droits (vérifiés dans les services) : carnet, imports, demandes, tableau de bord et COD pour tout membre actif
 * (OWNER ou MEMBER, réservations visibles de toute l'organisation) ; clés d'API pour l'OWNER seulement.
 * Erreurs : 403 {@code BUSINESS_ACCOUNT_REQUIRED} / {@code MEMBERSHIP_REVOKED} / {@code OWNER_REQUIRED},
 * 404 hors organisation, 409 {@code DUPLICATE_RECIPIENT} / {@code INVALID_TRANSITION} / {@code STALE_VERSION},
 * 422 {@code CSV_*}, {@code CARRIER_*}, {@code INVALID_PERIOD}.
 */
@RestController
@RequestMapping("/api/v1/customers/me/organization")
class B2bOrganizationController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final RecipientService recipients;
    private final ShipmentImportService imports;
    private final B2bDashboardService dashboard;
    private final ApiKeyService apiKeys;
    private final ManualShipmentService manual;

    B2bOrganizationController(RecipientService recipients, ShipmentImportService imports,
                              B2bDashboardService dashboard, ApiKeyService apiKeys, ManualShipmentService manual) {
        this.recipients = recipients;
        this.manual = manual;
        this.imports = imports;
        this.dashboard = dashboard;
        this.apiKeys = apiKeys;
    }

    // ---------------------------------------------------------------- Carnet de destinataires (US-B2B-03)

    @Operation(summary = "Carnet de destinataires", description = "Recherche sur nom, téléphone, ville. OWNER, MEMBER.")
    @GetMapping("/recipients")
    PageResponse<AddressView> recipients(@AuthenticationPrincipal Jwt jwt,
                                         @RequestParam(required = false) String search,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return recipients.list(CurrentUser.id(jwt), search, page, size);
    }

    @Operation(summary = "Ajouter un destinataire", description = "409 DUPLICATE_RECIPIENT si nom + téléphone + adresse existent déjà.")
    @PostMapping("/recipients")
    @ResponseStatus(HttpStatus.CREATED)
    AddressView addRecipient(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RecipientRequest request) {
        return recipients.add(CurrentUser.id(jwt), request.toData());
    }

    @Operation(summary = "Importer des destinataires (CSV)", description = "Doublons ignorés et comptés ; erreurs ligne/colonne/motif.")
    @PostMapping("/recipients/import")
    RecipientImportReport importRecipients(@AuthenticationPrincipal Jwt jwt,
                                           @Valid @RequestBody CsvUploadRequest request) {
        return recipients.importCsv(CurrentUser.id(jwt), request.content());
    }

    @Operation(summary = "Retirer un destinataire du carnet", description = "Archivage : l'adresse reste liée aux réservations passées.")
    @DeleteMapping("/recipients/{recipientId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archiveRecipient(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID recipientId) {
        recipients.archive(CurrentUser.id(jwt), recipientId);
    }

    // ---------------------------------------------------------------- Import d'expéditions (US-B2B-04)

    @Operation(summary = "Modèle CSV d'import d'expéditions")
    @GetMapping("/shipment-imports/template")
    ResponseEntity<String> template() {
        return csv(imports.template(), "modele_import_expeditions.csv");
    }

    @Operation(summary = "Importer un fichier CSV d'expéditions",
            description = "Validation ligne par ligne ; idempotent par référence commande (CA5). OWNER, MEMBER.")
    @PostMapping("/shipment-imports")
    @ResponseStatus(HttpStatus.CREATED)
    ShipmentImportBatchView importShipments(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody ShipmentImportRequest request) {
        return imports.importCsv(CurrentUser.id(jwt), request.fileName(), request.content(),
                request.carrierStrategy(), request.carrierTenantId());
    }

    @GetMapping("/shipment-imports")
    PageResponse<ShipmentImportBatchView> batches(@AuthenticationPrincipal Jwt jwt,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return imports.listBatches(CurrentUser.id(jwt), page, size);
    }

    @GetMapping("/shipment-imports/{batchId}")
    ShipmentImportBatchView batch(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID batchId) {
        return imports.getBatch(CurrentUser.id(jwt), batchId);
    }

    @Operation(summary = "Rapport d'erreurs d'un lot (CSV : ligne ; colonne ; motif)")
    @GetMapping("/shipment-imports/{batchId}/errors.csv")
    ResponseEntity<String> errorReport(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID batchId) {
        return csv(imports.errorReport(CurrentUser.id(jwt), batchId), "erreurs_import_" + batchId + ".csv");
    }

    // ---------------------------------------------------------------- Demandes d'expédition

    @GetMapping("/shipment-requests")
    PageResponse<ShipmentRequestView> shipmentRequests(@AuthenticationPrincipal Jwt jwt,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) UUID batchId,
                                                       @RequestParam(required = false) String search,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return imports.listRequests(CurrentUser.id(jwt), status, batchId, search, page, size);
    }

    @Operation(summary = "Créer une expédition unitaire",
            description = "Un seul colis saisi à la main (canal MANUAL), sans fichier. Référence générée si absente. "
                    + "OWNER, MEMBER.")
    @PostMapping("/shipment-requests")
    @ResponseStatus(HttpStatus.CREATED)
    ShipmentRequestView createShipment(@AuthenticationPrincipal Jwt jwt,
                                       @Valid @RequestBody ManualShipmentRequest request) {
        return manual.create(CurrentUser.id(jwt), request);
    }

    @Operation(summary = "Annuler une demande", description = "READY → CANCELLED ; 409 si déjà réservée ou annulée.")
    @PostMapping("/shipment-requests/{requestId}/cancel")
    ShipmentRequestView cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID requestId,
                               @RequestParam(required = false) Long version) {
        return imports.cancelRequest(CurrentUser.id(jwt), requestId, version);
    }

    // ---------------------------------------------------------------- Pilotage (US-B2B-11, US-B2B-12)

    @Operation(summary = "Tableau de bord", description = "Période [from, to] (30 derniers jours par défaut, 366 jours max).")
    @GetMapping("/dashboard")
    B2bDashboardView dashboard(@AuthenticationPrincipal Jwt jwt,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return dashboard.dashboard(CurrentUser.id(jwt), from, to);
    }

    @Operation(summary = "Export CSV des expéditions de la période (journalisé)")
    @GetMapping("/dashboard/export.csv")
    ResponseEntity<String> export(@AuthenticationPrincipal Jwt jwt,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return csv(dashboard.exportCsv(CurrentUser.id(jwt), from, to), "expeditions.csv");
    }

    @Operation(summary = "Suivi des montants contre-remboursement (COD)")
    @GetMapping("/cod")
    List<CodLineView> cod(@AuthenticationPrincipal Jwt jwt,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return dashboard.codLines(CurrentUser.id(jwt), from, to);
    }

    // ---------------------------------------------------------------- Clés d'API (US-B2B-07, OWNER)

    @GetMapping("/api-keys")
    List<ApiKeyView> apiKeys(@AuthenticationPrincipal Jwt jwt) {
        return apiKeys.list(CurrentUser.id(jwt));
    }

    @Operation(summary = "Créer une clé d'API", description = "La valeur (secret) n'est renvoyée qu'une fois. OWNER.")
    @PostMapping("/api-keys")
    @ResponseStatus(HttpStatus.CREATED)
    CreatedApiKey createApiKey(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateApiKeyRequest request) {
        return apiKeys.create(CurrentUser.id(jwt), request.name(), request.scopes(), request.expiresAt(),
                request.rateLimitPerMinute());
    }

    @Operation(summary = "Révoquer une clé d'API", description = "Refusée immédiatement aux appels suivants. OWNER.")
    @PostMapping("/api-keys/{keyId}/revoke")
    ApiKeyView revokeApiKey(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID keyId) {
        return apiKeys.revoke(CurrentUser.id(jwt), keyId);
    }

    private static ResponseEntity<String> csv(String body, String fileName) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString())
                .body(body);
    }
}
