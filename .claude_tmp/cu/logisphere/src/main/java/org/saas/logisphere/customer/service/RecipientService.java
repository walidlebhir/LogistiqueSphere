package org.saas.logisphere.customer.service;

import org.saas.logisphere.customer.dto.AddressData;
import org.saas.logisphere.customer.dto.AddressView;
import org.saas.logisphere.customer.dto.ImportError;
import org.saas.logisphere.customer.dto.RecipientImportReport;
import org.saas.logisphere.customer.infrastructure.entity.Address;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.repository.AddressRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.IsoCodes;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.web.PageResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Carnet de destinataires d'une organisation B2B (US-B2B-03) : saisie unitaire ou import CSV de destinataires
 * réutilisables, dédupliqués sur (nom, téléphone, adresse normalisée). Accessible à tout membre actif
 * (OWNER ou MEMBER) ; les destinataires appartiennent à l'organisation.
 */
@Service
@Transactional
public class RecipientService {

    /** Taille maximale d'un import de destinataires. */
    static final int MAX_ROWS = 5_000;

    /** En-têtes acceptés (normalisés) → champ ; les variantes anglaises sont acceptées. */
    private static final Map<String, String> HEADERS = Map.ofEntries(
            Map.entry("nom", "name"), Map.entry("name", "name"), Map.entry("destinataire", "name"),
            Map.entry("telephone", "phone"), Map.entry("phone", "phone"),
            Map.entry("adresse", "line1"), Map.entry("address", "line1"), Map.entry("address_line1", "line1"),
            Map.entry("complement", "line2"), Map.entry("address_line2", "line2"),
            Map.entry("ville", "city"), Map.entry("city", "city"),
            Map.entry("region", "region"),
            Map.entry("code_postal", "postalCode"), Map.entry("postal_code", "postalCode"),
            Map.entry("pays", "country"), Map.entry("country", "country"), Map.entry("country_code", "country"),
            Map.entry("libelle", "label"), Map.entry("label", "label"));

    private final AddressRepository addresses;
    private final OrganizationAccess access;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final B2bRules rules = new B2bRules();

    RecipientService(AddressRepository addresses, OrganizationAccess access, ApplicationEventPublisher events,
                     Clock clock) {
        this.addresses = addresses;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    /** Destinataires actifs, recherche sur nom, téléphone ou ville ; pagination bornée. */
    @Transactional(readOnly = true)
    public PageResponse<AddressView> list(UUID userId, String search, int page, int size) {
        Customer member = access.requireBusinessMember(userId);
        String q = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
        var result = addresses.searchRecipients(member.getOrganizationId(), q,
                PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size)));
        return PageResponse.of(result, CustomerService::addressView);
    }

    /** Ajoute un destinataire ; un doublon (même nom, téléphone et adresse) est refusé en 409 DUPLICATE_RECIPIENT. */
    /**
     * Ajoute le destinataire au carnet s'il n'y est pas déjà (même clé de dédoublonnage) ; sinon ne fait rien.
     * Utilisé par la saisie d'une expédition unitaire (« enregistrer dans le carnet »).
     *
     * @return vrai si le destinataire a été ajouté
     */
    public boolean saveIfAbsent(UUID userId, AddressData data) {
        Customer member = access.requireBusinessMember(userId);
        String key = dedupKey(data);
        if (addresses.existsByOrganizationIdAndDedupKeyAndArchivedAtIsNull(member.getOrganizationId(), key)) {
            return false;
        }
        addresses.save(Address.recipientOf(member.getOrganizationId(), CustomerService.details(data), key));
        return true;
    }

    public AddressView add(UUID userId, AddressData data) {
        Customer member = access.requireBusinessMember(userId);
        String key = dedupKey(data);
        if (addresses.existsByOrganizationIdAndDedupKeyAndArchivedAtIsNull(member.getOrganizationId(), key)) {
            throw new ConflictException("DUPLICATE_RECIPIENT", "Ce destinataire existe déjà dans le carnet");
        }
        Address saved = addresses.save(Address.recipientOf(member.getOrganizationId(),
                CustomerService.details(data), key));
        return CustomerService.addressView(saved);
    }

    /** Retire un destinataire du carnet (archivage : l'adresse reste liée aux réservations passées). */
    public void archive(UUID userId, UUID recipientId) {
        Customer member = access.requireBusinessMember(userId);
        Address address = addresses.findByOrganizationIdAndId(member.getOrganizationId(), recipientId)
                .filter(a -> a.getDedupKey() != null)
                .orElseThrow(() -> new NotFoundException("Destinataire introuvable"));
        address.archive(clock.instant());
    }

    /**
     * Import CSV (en-têtes : nom, telephone, adresse, complement, ville, region, code_postal, pays, libelle).
     * Chaque ligne est validée ; les doublons (dans le fichier ou déjà au carnet) sont ignorés et comptés ;
     * les lignes en erreur sont listées (ligne, colonne, motif) sans bloquer les lignes valides.
     */
    public RecipientImportReport importCsv(UUID userId, String content) {
        Customer member = access.requireBusinessMember(userId);
        CsvReader.Table table = CsvReader.parse(content, MAX_ROWS);
        Set<String> present = new HashSet<>();
        table.headers().forEach(h -> {
            if (HEADERS.containsKey(h)) {
                present.add(HEADERS.get(h));
            }
        });
        for (String required : List.of("name", "phone", "line1", "city")) {
            if (!present.contains(required)) {
                throw new DomainException("CSV_COLUMN_MISSING", "Colonne obligatoire absente : " + required);
            }
        }

        List<ImportError> errors = new ArrayList<>();
        List<Map.Entry<String, AddressData>> valid = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int duplicates = 0;
        for (CsvReader.Row row : table.rows()) {
            AddressData data = toData(row);
            List<ImportError> rowErrors = validate(row.line(), data);
            if (!rowErrors.isEmpty()) {
                errors.addAll(rowErrors);
                continue;
            }
            String key = dedupKey(data);
            if (!seen.add(key)) {
                duplicates++;
                continue;
            }
            valid.add(Map.entry(key, data));
        }
        Set<String> existing = valid.isEmpty() ? Set.of() : new HashSet<>(addresses.findExistingDedupKeys(
                member.getOrganizationId(), valid.stream().map(Map.Entry::getKey).toList()));
        int created = 0;
        for (Map.Entry<String, AddressData> entry : valid) {
            if (existing.contains(entry.getKey())) {
                duplicates++;
                continue;
            }
            addresses.save(Address.recipientOf(member.getOrganizationId(),
                    CustomerService.details(entry.getValue()), entry.getKey()));
            created++;
        }
        events.publishEvent(new AuditRecord(null, member.getUserId(), "B2B_RECIPIENTS_IMPORTED",
                "CUSTOMER_ORGANIZATION", member.getOrganizationId(),
                Map.of("created", created, "duplicates", duplicates, "errors", errors.size())));
        int errorRows = (int) errors.stream().map(ImportError::line).distinct().count();
        return new RecipientImportReport(created + duplicates + errorRows, created, duplicates, errors);
    }

    // ---------------------------------------------------------------- Interne

    private String dedupKey(AddressData d) {
        return rules.recipientDedupKey(d.contactName(), d.contactPhone(), d.line1(), d.city(), d.postalCode(),
                d.countryCode());
    }

    private static AddressData toData(CsvReader.Row row) {
        Map<String, String> v = new java.util.HashMap<>();
        row.values().keySet().forEach(h -> {
            String field = HEADERS.get(h);
            if (field != null && row.get(h) != null) {
                v.putIfAbsent(field, row.get(h));
            }
        });
        String country = v.getOrDefault("country", "MA").toUpperCase(Locale.ROOT);
        return new AddressData(v.get("label"), v.get("name"), v.get("phone"), v.get("line1"), v.get("line2"),
                v.get("city"), v.get("region"), v.get("postalCode"), country, null, null);
    }

    private List<ImportError> validate(int line, AddressData d) {
        List<ImportError> errors = new ArrayList<>();
        requireText(errors, line, "nom", d.contactName(), 150);
        if (d.contactPhone() == null) {
            errors.add(new ImportError(line, "telephone", "obligatoire"));
        } else if (!rules.isValidPhone(d.contactPhone())) {
            errors.add(new ImportError(line, "telephone", "numéro invalide"));
        }
        requireText(errors, line, "adresse", d.line1(), 255);
        requireText(errors, line, "ville", d.city(), 100);
        if (d.line2() != null && d.line2().length() > 255) {
            errors.add(new ImportError(line, "complement", "255 caractères maximum"));
        }
        if (d.label() != null && d.label().length() > 100) {
            errors.add(new ImportError(line, "libelle", "100 caractères maximum"));
        }
        if (d.region() != null && d.region().length() > 100) {
            errors.add(new ImportError(line, "region", "100 caractères maximum"));
        }
        if (d.postalCode() != null && d.postalCode().length() > 20) {
            errors.add(new ImportError(line, "code_postal", "20 caractères maximum"));
        }
        try {
            IsoCodes.requireCountry(d.countryCode());
        } catch (DomainException e) {
            errors.add(new ImportError(line, "pays", "code pays ISO à 2 lettres attendu (ex. MA)"));
        }
        return errors;
    }

    private static void requireText(List<ImportError> errors, int line, String column, String value, int max) {
        if (value == null || value.isBlank()) {
            errors.add(new ImportError(line, column, "obligatoire"));
        } else if (value.length() > max) {
            errors.add(new ImportError(line, column, max + " caractères maximum"));
        }
    }
}
