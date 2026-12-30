package org.saas.logisphere.customer.service;

import org.saas.logisphere.carrier.service.CarrierService;
import org.saas.logisphere.customer.dto.ApiKeyPrincipal;
import org.saas.logisphere.customer.dto.ApiScopes;
import org.saas.logisphere.customer.dto.ApiShipmentRequest;
import org.saas.logisphere.customer.dto.ImportError;
import org.saas.logisphere.customer.dto.ManualShipmentRequest;
import org.saas.logisphere.customer.dto.ShipmentImportBatchView;
import org.saas.logisphere.customer.dto.ShipmentRequestView;
import org.saas.logisphere.customer.infrastructure.entity.CarrierStrategy;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.ImportSource;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentImportBatch;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequest;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequestStatus;
import org.saas.logisphere.customer.infrastructure.repository.ShipmentImportBatchRepository;
import org.saas.logisphere.customer.infrastructure.repository.ShipmentRequestRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.shared.domain.IsoCodes;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Expéditions en masse et par API d'une organisation B2B.
 * <ul>
 *   <li>US-B2B-04 : modèle CSV fourni (CA1), validation ligne par ligne avec rapport d'erreurs téléchargeable (CA2),
 *   choix du transporteur pour tout le lot ou « moins cher par ligne » (CA3), import idempotent par référence
 *   commande (CA5).</li>
 *   <li>US-B2B-08 : création unitaire par API avec en-tête {@code Idempotency-Key} (même clé → même résultat).</li>
 * </ul>
 * Les lignes valides deviennent des demandes {@code READY}. La création des réservations (une par transporteur,
 * avec vérification du quota {@code SHIPMENTS}, CA4) sera branchée sur le moteur de réservation : le module
 * booking n'expose pas encore de service de création.
 */
@Service
@Transactional
public class ShipmentImportService {

    static final int MAX_ROWS = 5_000;
    static final String DEFAULT_CURRENCY = "MAD";
    static final String DEFAULT_COUNTRY = "MA";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Colonnes du modèle CSV, dans l'ordre (en-têtes français, US-B2B-04 CA1). */
    public static final List<String> TEMPLATE_COLUMNS = List.of("reference_commande", "destinataire", "telephone",
            "adresse", "ville", "code_postal", "pays", "poids_kg", "longueur_cm", "largeur_cm", "hauteur_cm",
            "contenu", "valeur_declaree", "montant_cod", "devise");

    /** En-têtes acceptés (normalisés) → colonne du modèle ; variantes anglaises acceptées. */
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("order_reference", "reference_commande"), Map.entry("reference", "reference_commande"),
            Map.entry("recipient_name", "destinataire"), Map.entry("nom", "destinataire"),
            Map.entry("recipient_phone", "telephone"), Map.entry("phone", "telephone"),
            Map.entry("address", "adresse"), Map.entry("address_line1", "adresse"),
            Map.entry("city", "ville"), Map.entry("postal_code", "code_postal"),
            Map.entry("country", "pays"), Map.entry("country_code", "pays"),
            Map.entry("weight_kg", "poids_kg"), Map.entry("poids", "poids_kg"),
            Map.entry("length_cm", "longueur_cm"), Map.entry("width_cm", "largeur_cm"),
            Map.entry("height_cm", "hauteur_cm"), Map.entry("contents", "contenu"),
            Map.entry("declared_value", "valeur_declaree"), Map.entry("cod_amount", "montant_cod"),
            Map.entry("cod", "montant_cod"), Map.entry("currency", "devise"));

    private static final List<String> REQUIRED = List.of("reference_commande", "destinataire", "telephone",
            "adresse", "ville", "poids_kg", "contenu");

    private final ShipmentImportBatchRepository batches;
    private final ShipmentRequestRepository requests;
    private final OrganizationAccess access;
    private final CarrierService carriers;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final B2bRules rules = new B2bRules();

    ShipmentImportService(ShipmentImportBatchRepository batches, ShipmentRequestRepository requests,
                          OrganizationAccess access, CarrierService carriers, ApplicationEventPublisher events,
                          Clock clock) {
        this.batches = batches;
        this.requests = requests;
        this.access = access;
        this.carriers = carriers;
        this.events = events;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- Modèle et import CSV (US-B2B-04)

    /** Modèle CSV (séparateur « ; », exemple d'une ligne). */
    public String template() {
        return String.join(";", TEMPLATE_COLUMNS) + "\r\n"
                + "CMD-0001;Amina El Fassi;+212 661 23 45 67;12 bd Zerktouni;Casablanca;20000;MA;2,5;30;20;15;"
                + "Vêtements;450,00;450,00;MAD\r\n";
    }

    /**
     * Valide et importe un fichier. Résultat : lot VALIDATED, PARTIALLY_VALIDATED ou REJECTED. Les lignes
     * dont la référence commande existe déjà (ou est répétée dans le fichier) sont comptées comme doublons et
     * ne créent rien : réimporter le même fichier est sans effet (CA5).
     */
    public ShipmentImportBatchView importCsv(UUID userId, String fileName, String content, String strategy,
                                             UUID carrierTenantId) {
        Customer member = access.requireBusinessMember(userId);
        CarrierStrategy carrierStrategy = carrierStrategy(strategy, carrierTenantId);
        CsvReader.Table table = CsvReader.parse(content, MAX_ROWS);
        Map<String, String> columns = resolveColumns(table.headers());

        ShipmentImportBatch batch = batches.save(ShipmentImportBatch.open(member.getOrganizationId(),
                member.getId(), ImportSource.CSV, sanitizeFileName(fileName), carrierStrategy, carrierTenantId));

        List<ImportError> errors = new ArrayList<>();
        List<ShipmentRequest.Details> valid = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int duplicates = 0;
        for (CsvReader.Row row : table.rows()) {
            List<ImportError> rowErrors = new ArrayList<>();
            ShipmentRequest.Details details = parseRow(row, columns, carrierStrategy, carrierTenantId, rowErrors);
            if (!rowErrors.isEmpty()) {
                errors.addAll(rowErrors);
            } else if (!seen.add(details.orderReference())) {
                duplicates++; // référence répétée dans le fichier
            } else {
                valid.add(details);
            }
        }

        Set<String> existing = valid.isEmpty() ? Set.of() : new HashSet<>(requests.findExistingReferences(
                member.getOrganizationId(), valid.stream().map(ShipmentRequest.Details::orderReference).toList()));
        int created = 0;
        ShipmentRequest.Origin origin = new ShipmentRequest.Origin(member.getOrganizationId(), ImportSource.CSV,
                batch.getId(), member.getId(), null, null);
        for (ShipmentRequest.Details details : valid) {
            if (existing.contains(details.orderReference())) {
                duplicates++;
                continue;
            }
            requests.save(ShipmentRequest.create(origin, details));
            created++;
        }
        int errorRows = (int) errors.stream().map(ImportError::line).distinct().count();
        batch.complete(created + duplicates + errorRows, created, duplicates, errorRows,
                JSON.writeValueAsString(errors));
        events.publishEvent(new AuditRecord(null, member.getUserId(), "B2B_SHIPMENTS_IMPORTED",
                "SHIPMENT_IMPORT_BATCH", batch.getId(), Map.of("organizationId", member.getOrganizationId(),
                "created", created, "duplicates", duplicates, "errorRows", errorRows)));
        return batchView(batch);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShipmentImportBatchView> listBatches(UUID userId, int page, int size) {
        Customer member = access.requireBusinessMember(userId);
        return PageResponse.of(batches.findAllByOrganizationIdOrderByCreatedAtDesc(member.getOrganizationId(),
                PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size))), ShipmentImportService::batchView);
    }

    @Transactional(readOnly = true)
    public ShipmentImportBatchView getBatch(UUID userId, UUID batchId) {
        return batchView(requireBatch(access.requireBusinessMember(userId), batchId));
    }

    /** Rapport d'erreurs téléchargeable (CSV ligne ; colonne ; motif), US-B2B-04 CA2. */
    @Transactional(readOnly = true)
    public String errorReport(UUID userId, UUID batchId) {
        ShipmentImportBatch batch = requireBatch(access.requireBusinessMember(userId), batchId);
        StringBuilder csv = new StringBuilder("ligne;colonne;motif\r\n");
        for (ImportError e : readErrors(batch.getErrors())) {
            csv.append(e.line()).append(';').append(CsvReader.escape(e.column(), ';')).append(';')
                    .append(CsvReader.escape(e.reason(), ';')).append("\r\n");
        }
        return csv.toString();
    }

    // ---------------------------------------------------------------- Demandes d'expédition

    /** Demandes de l'organisation (toutes, quel que soit le membre créateur : RG-B2B-01). */
    @Transactional(readOnly = true)
    public PageResponse<ShipmentRequestView> listRequests(UUID userId, String status, UUID batchId, String search,
                                                          int page, int size) {
        Customer member = access.requireBusinessMember(userId);
        return PageResponse.of(requests.search(member.getOrganizationId(), requestStatus(status), batchId,
                        search == null ? "" : search.strip().toLowerCase(Locale.ROOT),
                        PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size))),
                ShipmentImportService::requestView);
    }

    /** Annule une demande encore READY (409 sinon) ; verrou optimiste sur la version lue (RG-TR-42). */
    public ShipmentRequestView cancelRequest(UUID userId, UUID requestId, Long expectedVersion) {
        Customer member = access.requireBusinessMember(userId);
        ShipmentRequest request = requests.findByOrganizationIdAndId(member.getOrganizationId(), requestId)
                .orElseThrow(() -> new NotFoundException("Demande d'expédition introuvable"));
        if (expectedVersion != null && !expectedVersion.equals(request.getVersion())) {
            throw new ConflictException("STALE_VERSION", "La demande a été modifiée entre-temps ; rechargez");
        }
        request.cancel(clock.instant());
        events.publishEvent(new AuditRecord(null, member.getUserId(), "B2B_SHIPMENT_REQUEST_CANCELLED",
                "SHIPMENT_REQUEST", request.getId(), Map.of("organizationId", member.getOrganizationId())));
        return requestView(request);
    }

    // ---------------------------------------------------------------- Expédition unitaire (un seul colis)

    /**
     * Crée UNE demande d'expédition saisie dans l'espace pro (canal MANUAL), pour un envoi ponctuel sans fichier.
     * Mêmes règles que l'import : référence unique dans l'organisation (409 {@code DUPLICATE_ORDER_REFERENCE}),
     * téléphone, pays, devise et montants validés, transporteur imposé publié. Référence absente → générée.
     */
    public ShipmentRequestView createManual(UUID userId, ManualShipmentRequest body) {
        Customer member = access.requireBusinessMember(userId);
        String reference = body.orderReference() == null || body.orderReference().isBlank()
                ? generateReference(member.getOrganizationId())
                : body.orderReference().strip();
        if (requests.findByOrganizationIdAndOrderReference(member.getOrganizationId(), reference).isPresent()) {
            throw new ConflictException("DUPLICATE_ORDER_REFERENCE", "Référence commande déjà utilisée");
        }
        if (!rules.isValidPhone(body.recipientPhone())) {
            throw new DomainException("INVALID_PHONE", "Numéro de téléphone du destinataire invalide");
        }
        CarrierStrategy strategy = body.carrierTenantId() == null ? CarrierStrategy.CHEAPEST
                : CarrierStrategy.FIXED_CARRIER;
        carrierStrategy(strategy.name(), body.carrierTenantId());
        ShipmentRequest.Details details = new ShipmentRequest.Details(reference, body.recipientName().strip(),
                body.recipientPhone().strip(), body.addressLine1().strip(), body.city().strip(), body.postalCode(),
                body.countryCode(), body.weightKg(), body.lengthCm(), body.widthCm(), body.heightCm(),
                body.contents().strip(), body.declaredValue(), body.codAmount(),
                body.currency() == null ? DEFAULT_CURRENCY : body.currency(), strategy, body.carrierTenantId());
        ShipmentRequest created = requests.save(ShipmentRequest.create(new ShipmentRequest.Origin(
                member.getOrganizationId(), ImportSource.MANUAL, null, member.getId(), null, null), details));
        events.publishEvent(new AuditRecord(null, member.getUserId(), "B2B_SHIPMENT_REQUEST_CREATED",
                "SHIPMENT_REQUEST", created.getId(), Map.of("organizationId", member.getOrganizationId(),
                "orderReference", reference)));
        return requestView(created);
    }

    /** Référence lisible « EXP-AAMMJJ-XXXXXX », tirée jusqu'à être libre dans l'organisation. */
    private String generateReference(UUID organizationId) {
        String day = java.time.LocalDate.now(clock).format(java.time.format.DateTimeFormatter.ofPattern("yyMMdd"));
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "EXP-" + day + "-"
                    + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
            if (requests.findByOrganizationIdAndOrderReference(organizationId, candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new ConflictException("DUPLICATE_ORDER_REFERENCE", "Impossible de générer une référence libre");
    }

    // ---------------------------------------------------------------- API publique (US-B2B-08)

    /** Résultat d'une création par API : {@code created = false} quand la clé d'idempotence est rejouée. */
    public record ApiCreation(ShipmentRequestView request, boolean created) {
    }

    /**
     * Crée une demande par API (droit {@code bookings:write}). Même {@code Idempotency-Key} et même référence →
     * la demande initiale est renvoyée sans effet ; même clé pour une autre référence → 422
     * {@code IDEMPOTENCY_KEY_REUSED} ; référence déjà utilisée sans la même clé → 409 {@code DUPLICATE_ORDER_REFERENCE}.
     */
    public ApiCreation createFromApi(ApiKeyPrincipal caller, String idempotencyKey, ApiShipmentRequest body) {
        requireScope(caller, ApiScopes.BOOKINGS_WRITE);
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
            throw new DomainException("IDEMPOTENCY_KEY_REQUIRED",
                    "En-tête Idempotency-Key obligatoire (100 caractères maximum)");
        }
        String key = idempotencyKey.strip();
        var replay = requests.findByOrganizationIdAndIdempotencyKey(caller.organizationId(), key);
        if (replay.isPresent()) {
            if (!replay.get().getOrderReference().equals(body.orderReference().strip())) {
                throw new DomainException("IDEMPOTENCY_KEY_REUSED",
                        "Cette clé d'idempotence a déjà servi pour une autre demande");
            }
            return new ApiCreation(requestView(replay.get()), false);
        }
        if (requests.findByOrganizationIdAndOrderReference(caller.organizationId(), body.orderReference().strip())
                .isPresent()) {
            throw new ConflictException("DUPLICATE_ORDER_REFERENCE", "Référence commande déjà utilisée");
        }
        CarrierStrategy strategy = body.carrierTenantId() == null ? CarrierStrategy.CHEAPEST
                : CarrierStrategy.FIXED_CARRIER;
        carrierStrategy(strategy.name(), body.carrierTenantId());
        ShipmentRequest.Details details = new ShipmentRequest.Details(body.orderReference(), body.recipientName(),
                body.recipientPhone(), body.addressLine1(), body.city(), body.postalCode(), body.countryCode(),
                body.weightKg(), body.lengthCm(), body.widthCm(), body.heightCm(), body.contents(),
                body.declaredValue(), body.codAmount(), body.currency() == null ? DEFAULT_CURRENCY : body.currency(),
                strategy, body.carrierTenantId());
        ShipmentRequest created = requests.save(ShipmentRequest.create(new ShipmentRequest.Origin(
                caller.organizationId(), ImportSource.API, null, null, caller.keyId(), key), details));
        return new ApiCreation(requestView(created), true);
    }

    /** Lecture par référence commande (droit {@code tracking:read}), limitée à l'organisation de la clé. */
    @Transactional(readOnly = true)
    public ShipmentRequestView findForApi(ApiKeyPrincipal caller, String orderReference) {
        requireScope(caller, ApiScopes.TRACKING_READ);
        return requests.findByOrganizationIdAndOrderReference(caller.organizationId(), orderReference)
                .map(ShipmentImportService::requestView)
                .orElseThrow(() -> new NotFoundException("Demande d'expédition introuvable"));
    }

    // ---------------------------------------------------------------- Interne

    static void requireScope(ApiKeyPrincipal caller, String scope) {
        if (caller == null || !caller.has(scope)) {
            throw new ForbiddenOperationException("API_SCOPE_MISSING", "Droit requis pour cette clé : " + scope);
        }
    }

    private CarrierStrategy carrierStrategy(String value, UUID carrierTenantId) {
        CarrierStrategy strategy;
        try {
            strategy = CarrierStrategy.valueOf(Objects.requireNonNull(value, "carrierStrategy"));
        } catch (IllegalArgumentException e) {
            throw new DomainException("CARRIER_SELECTION_INVALID", "Stratégie de transporteur inconnue : " + value);
        }
        if (strategy == CarrierStrategy.FIXED_CARRIER) {
            if (carrierTenantId == null) {
                throw new DomainException("CARRIER_SELECTION_INVALID", "Choisissez le transporteur du lot");
            }
            if (!carriers.isPublishedCarrier(carrierTenantId)) {
                throw new DomainException("CARRIER_NOT_AVAILABLE", "Ce transporteur n'est pas disponible");
            }
        } else if (carrierTenantId != null) {
            throw new DomainException("CARRIER_SELECTION_INVALID",
                    "Pas de transporteur imposé avec la stratégie « moins cher »");
        }
        return strategy;
    }

    /** Associe chaque en-tête du fichier à une colonne du modèle ; refuse un fichier sans colonne obligatoire. */
    private static Map<String, String> resolveColumns(List<String> headers) {
        Map<String, String> columns = new HashMap<>();
        for (String header : headers) {
            String column = TEMPLATE_COLUMNS.contains(header) ? header : ALIASES.get(header);
            if (column != null) {
                columns.putIfAbsent(column, header);
            }
        }
        List<String> missing = REQUIRED.stream().filter(c -> !columns.containsKey(c)).toList();
        if (!missing.isEmpty()) {
            throw new DomainException("CSV_COLUMN_MISSING", "Colonnes obligatoires absentes : "
                    + String.join(", ", missing));
        }
        return columns;
    }

    private ShipmentRequest.Details parseRow(CsvReader.Row row, Map<String, String> columns, CarrierStrategy strategy,
                                             UUID carrierTenantId, List<ImportError> errors) {
        int line = row.line();
        String reference = text(row, columns, "reference_commande", 100, true, errors);
        String name = text(row, columns, "destinataire", 150, true, errors);
        String phone = text(row, columns, "telephone", 30, true, errors);
        if (phone != null && !rules.isValidPhone(phone)) {
            errors.add(new ImportError(line, "telephone", "numéro invalide"));
        }
        String address = text(row, columns, "adresse", 255, true, errors);
        String city = text(row, columns, "ville", 100, true, errors);
        String postalCode = text(row, columns, "code_postal", 20, false, errors);
        String country = upper(value(row, columns, "pays"), DEFAULT_COUNTRY);
        try {
            IsoCodes.requireCountry(country);
        } catch (DomainException e) {
            errors.add(new ImportError(line, "pays", "code pays ISO à 2 lettres attendu (ex. MA)"));
        }
        BigDecimal weight = decimal(row, columns, "poids_kg", errors);
        if (weight == null && errors.stream().noneMatch(e -> e.line() == line && "poids_kg".equals(e.column()))) {
            errors.add(new ImportError(line, "poids_kg", "obligatoire"));
        } else if (weight != null && (weight.signum() <= 0 || weight.compareTo(new BigDecimal("10000")) > 0)) {
            errors.add(new ImportError(line, "poids_kg", "doit être compris entre 0 et 10 000 kg"));
        }
        BigDecimal length = positive(row, columns, "longueur_cm", errors);
        BigDecimal width = positive(row, columns, "largeur_cm", errors);
        BigDecimal height = positive(row, columns, "hauteur_cm", errors);
        String contents = text(row, columns, "contenu", 255, true, errors);
        BigDecimal declared = amount(row, columns, "valeur_declaree", errors);
        BigDecimal cod = amount(row, columns, "montant_cod", errors);
        String currency = upper(value(row, columns, "devise"), DEFAULT_CURRENCY);
        try {
            IsoCodes.requireCurrency(currency);
        } catch (DomainException e) {
            errors.add(new ImportError(line, "devise", "devise ISO 4217 attendue (ex. MAD)"));
        }
        return new ShipmentRequest.Details(reference, name, phone, address, city, postalCode, country, weight,
                length, width, height, contents, declared, cod, currency, strategy, carrierTenantId);
    }

    private static String value(CsvReader.Row row, Map<String, String> columns, String column) {
        String header = columns.get(column);
        return header == null ? null : row.get(header);
    }

    private static String text(CsvReader.Row row, Map<String, String> columns, String column, int max,
                               boolean required, List<ImportError> errors) {
        String v = value(row, columns, column);
        if (v == null && required) {
            errors.add(new ImportError(row.line(), column, "obligatoire"));
        } else if (v != null && v.length() > max) {
            errors.add(new ImportError(row.line(), column, max + " caractères maximum"));
        }
        return v;
    }

    private BigDecimal decimal(CsvReader.Row row, Map<String, String> columns, String column,
                               List<ImportError> errors) {
        try {
            return rules.parseDecimal(value(row, columns, column));
        } catch (DomainException e) {
            errors.add(new ImportError(row.line(), column, "nombre invalide"));
            return null;
        }
    }

    private BigDecimal positive(CsvReader.Row row, Map<String, String> columns, String column,
                                List<ImportError> errors) {
        BigDecimal v = decimal(row, columns, column, errors);
        if (v != null && (v.signum() <= 0 || v.compareTo(new BigDecimal("10000")) > 0)) {
            errors.add(new ImportError(row.line(), column, "doit être compris entre 0 et 10 000"));
        }
        return v;
    }

    private BigDecimal amount(CsvReader.Row row, Map<String, String> columns, String column,
                              List<ImportError> errors) {
        BigDecimal v = decimal(row, columns, column, errors);
        if (v != null && (v.signum() < 0 || v.scale() > 2)) {
            errors.add(new ImportError(row.line(), column, "montant positif, 2 décimales maximum"));
        }
        return v;
    }

    private static String upper(String value, String fallback) {
        return value == null ? fallback : value.strip().toUpperCase(Locale.ROOT);
    }

    private static String sanitizeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return null;
        }
        String name = fileName.replaceAll("[\\\\/\\r\\n\\t]", "_").strip();
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    private static ShipmentRequestStatus requestStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ShipmentRequestStatus.valueOf(status.strip());
        } catch (IllegalArgumentException e) {
            throw new DomainException("INVALID_STATUS", "Statut inconnu : " + status);
        }
    }

    private ShipmentImportBatch requireBatch(Customer member, UUID batchId) {
        return batches.findByOrganizationIdAndId(member.getOrganizationId(), batchId)
                .orElseThrow(() -> new NotFoundException("Lot d'import introuvable"));
    }

    static List<ImportError> readErrors(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return List.of(JSON.readValue(json, ImportError[].class));
    }

    static ShipmentImportBatchView batchView(ShipmentImportBatch b) {
        return new ShipmentImportBatchView(b.getId(), b.getSource().name(), b.getFileName(),
                b.getCarrierStrategy().name(), b.getCarrierTenantId(), b.getTotalRows(), b.getCreatedRows(),
                b.getDuplicateRows(), b.getErrorRows(), b.getStatus().name(), readErrors(b.getErrors()),
                b.getCreatedAt());
    }

    static ShipmentRequestView requestView(ShipmentRequest r) {
        return new ShipmentRequestView(r.getId(), r.getBatchId(), r.getSource().name(), r.getOrderReference(),
                r.getRecipientName(), r.getRecipientPhone(), r.getAddressLine1(), r.getCity(), r.getPostalCode(),
                r.getCountryCode(), r.getWeightKg(), r.getLengthCm(), r.getWidthCm(), r.getHeightCm(),
                r.getContents(), r.getDeclaredValue(), r.getCodAmount(), r.getCurrency(),
                r.getCarrierStrategy().name(), r.getCarrierTenantId(), r.getStatus().name(), r.getBookingId(),
                r.getCreatedAt(), r.getVersion());
    }
}
