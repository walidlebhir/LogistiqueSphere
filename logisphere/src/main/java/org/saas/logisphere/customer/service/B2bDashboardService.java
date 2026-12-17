package org.saas.logisphere.customer.service;

import org.saas.logisphere.customer.dto.B2bDashboardView;
import org.saas.logisphere.customer.dto.B2bDashboardView.AmountByCurrency;
import org.saas.logisphere.customer.dto.B2bDashboardView.DailyVolume;
import org.saas.logisphere.customer.dto.CodLineView;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequest;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequestStatus;
import org.saas.logisphere.customer.infrastructure.repository.ShipmentImportBatchRepository;
import org.saas.logisphere.customer.infrastructure.repository.ShipmentRequestRepository;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.DomainException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pilotage d'une organisation B2B : tableau de bord et export (US-B2B-11), suivi des montants COD (US-B2B-12).
 * <p>
 * Calculé sur les demandes d'expédition de l'organisation. Les indicateurs de transport (taux de livraison, délais,
 * échecs, dépenses par transporteur) et les statuts COD « collecté » / « reversé » viendront des modules
 * booking, shipment et settlement quand ils exposeront leurs lectures ; d'ici là le COD est « à collecter ».
 * Les dates d'affichage sont calculées dans le fuseau Africa/Casablanca (RG-TR-06), le stockage reste en UTC.
 */
@Service
@Transactional(readOnly = true)
public class B2bDashboardService {

    static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    static final int MAX_PERIOD_DAYS = 366;

    private final ShipmentRequestRepository requests;
    private final ShipmentImportBatchRepository batches;
    private final OrganizationAccess access;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    B2bDashboardService(ShipmentRequestRepository requests, ShipmentImportBatchRepository batches,
                        OrganizationAccess access, ApplicationEventPublisher events, Clock clock) {
        this.requests = requests;
        this.batches = batches;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    /** Indicateurs de la période [from, to] (30 derniers jours par défaut). */
    public B2bDashboardView dashboard(UUID userId, LocalDate from, LocalDate to) {
        Customer member = access.requireBusinessMember(userId);
        Period period = period(from, to);
        List<ShipmentRequest> list = load(member.getOrganizationId(), period);

        Map<String, Long> byStatus = new TreeMap<>();
        for (ShipmentRequestStatus s : ShipmentRequestStatus.values()) {
            byStatus.put(s.name(), 0L);
        }
        list.forEach(r -> byStatus.merge(r.getStatus().name(), 1L, Long::sum));
        Map<String, Long> bySource = list.stream()
                .collect(Collectors.groupingBy(r -> r.getSource().name(), TreeMap::new, Collectors.counting()));

        Map<LocalDate, Long> perDay = new TreeMap<>();
        for (LocalDate d = period.from(); !d.isAfter(period.to()); d = d.plusDays(1)) {
            perDay.put(d, 0L);
        }
        list.forEach(r -> perDay.merge(r.getCreatedAt().atZone(ZONE).toLocalDate(), 1L, Long::sum));

        List<ShipmentRequest> active = list.stream()
                .filter(r -> r.getStatus() != ShipmentRequestStatus.CANCELLED).toList();
        var importPage = batches.findAllByOrganizationIdOrderByCreatedAtDesc(member.getOrganizationId(),
                Pageable.ofSize(500));
        long importBatches = importPage.getContent().stream()
                .filter(b -> period.contains(b.getCreatedAt().atZone(ZONE).toLocalDate())).count();
        long importErrors = importPage.getContent().stream()
                .filter(b -> period.contains(b.getCreatedAt().atZone(ZONE).toLocalDate()))
                .mapToLong(b -> b.getErrorRows()).sum();

        return new B2bDashboardView(period.from(), period.to(), list.size(), byStatus, bySource,
                perDay.entrySet().stream().map(e -> new DailyVolume(e.getKey(), e.getValue())).toList(),
                sumByCurrency(active.stream().filter(ShipmentRequest::hasCashOnDelivery).toList(),
                        ShipmentRequest::getCodAmount),
                sumByCurrency(active.stream().filter(r -> r.getDeclaredValue() != null).toList(),
                        ShipmentRequest::getDeclaredValue),
                importBatches, importErrors);
    }

    /** Export CSV des demandes de la période (US-B2B-11 CA2), ouvrable dans Excel (séparateur « ; », BOM UTF-8). */
    public String exportCsv(UUID userId, LocalDate from, LocalDate to) {
        Customer member = access.requireBusinessMember(userId);
        Period period = period(from, to);
        List<ShipmentRequest> list = load(member.getOrganizationId(), period);
        StringBuilder csv = new StringBuilder("﻿");
        csv.append("date;reference_commande;destinataire;ville;pays;poids_kg;valeur_declaree;montant_cod;devise;"
                + "canal;statut\r\n");
        for (ShipmentRequest r : list) {
            csv.append(String.join(";",
                    r.getCreatedAt().atZone(ZONE).toLocalDate().toString(),
                    CsvReader.escape(r.getOrderReference(), ';'),
                    CsvReader.escape(r.getRecipientName(), ';'),
                    CsvReader.escape(r.getCity(), ';'),
                    r.getCountryCode(),
                    plain(r.getWeightKg()),
                    plain(r.getDeclaredValue()),
                    plain(r.getCodAmount()),
                    r.getCurrency(),
                    r.getSource().name(),
                    r.getStatus().name())).append("\r\n");
        }
        // RG-TR-60 : un export de données est une action sensible.
        events.publishEvent(new AuditRecord(null, member.getUserId(), "B2B_SHIPMENTS_EXPORTED",
                "CUSTOMER_ORGANIZATION", member.getOrganizationId(),
                Map.of("from", period.from().toString(), "to", period.to().toString(), "rows", list.size())));
        return csv.toString();
    }

    /** Suivi des montants contre-remboursement de la période (US-B2B-12), hors demandes annulées. */
    public List<CodLineView> codLines(UUID userId, LocalDate from, LocalDate to) {
        Customer member = access.requireBusinessMember(userId);
        return load(member.getOrganizationId(), period(from, to)).stream()
                .filter(ShipmentRequest::hasCashOnDelivery)
                .filter(r -> r.getStatus() != ShipmentRequestStatus.CANCELLED)
                .map(r -> new CodLineView(r.getId(), r.getOrderReference(), r.getRecipientName(), r.getCity(),
                        r.getCodAmount(), r.getCurrency(), r.getStatus().name(), "TO_COLLECT", r.getBookingId(),
                        r.getCreatedAt(), null))
                .toList();
    }

    // ---------------------------------------------------------------- Interne

    record Period(LocalDate from, LocalDate to) {

        boolean contains(LocalDate d) {
            return !d.isBefore(from) && !d.isAfter(to);
        }
    }

    Period period(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now(clock.withZone(ZONE)) : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new DomainException("INVALID_PERIOD", "La date de début doit précéder la date de fin");
        }
        if (start.plusDays(MAX_PERIOD_DAYS).isBefore(end)) {
            throw new DomainException("INVALID_PERIOD", "Période limitée à " + MAX_PERIOD_DAYS + " jours");
        }
        return new Period(start, end);
    }

    private List<ShipmentRequest> load(UUID organizationId, Period period) {
        return requests.findAllByOrganizationIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
                organizationId, period.from().atStartOfDay(ZONE).toInstant(),
                period.to().plusDays(1).atStartOfDay(ZONE).toInstant());
    }

    /** Somme par devise : on n'additionne jamais deux devises différentes (RG-TR-30). */
    static List<AmountByCurrency> sumByCurrency(List<ShipmentRequest> list,
                                                Function<ShipmentRequest, BigDecimal> amount) {
        Map<String, List<ShipmentRequest>> byCurrency = list.stream()
                .collect(Collectors.groupingBy(ShipmentRequest::getCurrency, TreeMap::new, Collectors.toList()));
        List<AmountByCurrency> out = new ArrayList<>();
        byCurrency.forEach((currency, items) -> out.add(new AmountByCurrency(currency,
                items.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2),
                items.size())));
        return out;
    }

    private static String plain(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }
}
