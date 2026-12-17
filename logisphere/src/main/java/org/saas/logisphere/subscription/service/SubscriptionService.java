package org.saas.logisphere.subscription.service;

import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.subscription.dto.ApplyEntitlements;
import org.saas.logisphere.subscription.dto.EntitlementSyncResult;
import org.saas.logisphere.subscription.dto.EntitlementsUpdated;
import org.saas.logisphere.subscription.dto.PlanChangeRequest;
import org.saas.logisphere.subscription.dto.PlanChangeRequestView;
import org.saas.logisphere.subscription.dto.PlanChangeRequested;
import org.saas.logisphere.subscription.dto.QuotaUsageView;
import org.saas.logisphere.subscription.dto.TenantUsageView;
import org.saas.logisphere.subscription.infrastructure.entity.EntitlementStatus;
import org.saas.logisphere.subscription.infrastructure.entity.QuotaExceededException;
import org.saas.logisphere.subscription.infrastructure.entity.SubscriptionEntitlement;
import org.saas.logisphere.subscription.infrastructure.entity.UsageCounter;
import org.saas.logisphere.subscription.infrastructure.entity.UsageMetric;
import org.saas.logisphere.subscription.infrastructure.repository.SubscriptionEntitlementRepository;
import org.saas.logisphere.subscription.infrastructure.repository.UsageCounterRepository;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Quotas de l'abonnement (RG-TR-50), contrôlés <b>côté serveur</b> avant chaque création.
 * <p>
 * Deux familles de métriques :
 * <ul>
 *   <li><b>stock</b> ({@code USERS}, {@code VEHICLES}) : un compteur permanent, incrémenté à la création et
 *   décrémenté à l'archivage ;</li>
 *   <li><b>flux mensuel</b> ({@code SHIPMENTS}, {@code API_CALLS}, {@code AI_TOKENS}) : un compteur par mois.</li>
 * </ul>
 * La consommation passe par un UPDATE conditionnel atomique ({@code tryConsume}) : deux créations simultanées
 * ne peuvent pas dépasser la limite. La limite vient de la dernière version des droits Odoo
 * ({@code subscription_entitlement.quotas}) ; sans droits synchronisés, le quota est illimité.
 * <p>
 * Réception des droits Odoo ({@link #applyEntitlements}) : Odoo reste la source de vérité commerciale
 * (RG-LFA-01) ; Spring Boot garde une copie versionnée. Une version plus ancienne que celle appliquée est
 * ignorée et journalisée (US-SYS-02), la même version rejouée est sans effet (RG-LFA-02).
 */
@Service
@Transactional(readOnly = true)
public class SubscriptionService {

    /** Bornes du compteur « permanent » des métriques de stock. */
    private static final LocalDate STOCK_START = LocalDate.of(2000, 1, 1);
    private static final LocalDate STOCK_END = LocalDate.of(9999, 12, 31);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);
    /** Clés de quotas acceptées dans les droits Odoo (une par métrique). */
    private static final Set<String> QUOTA_KEYS = Arrays.stream(UsageMetric.values())
            .map(SubscriptionService::quotaKey).collect(Collectors.toUnmodifiableSet());

    private final UsageCounterRepository counters;
    private final SubscriptionEntitlementRepository entitlements;
    private final TenantService tenants;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    SubscriptionService(UsageCounterRepository counters, SubscriptionEntitlementRepository entitlements,
                        TenantService tenants, ApplicationEventPublisher events, Clock clock) {
        this.counters = counters;
        this.entitlements = entitlements;
        this.tenants = tenants;
        this.events = events;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- Odoo (API interne)

    /**
     * Applique une nouvelle version des droits envoyée par Odoo (US-LFA-07). Idempotent par
     * {@code entitlementVersion} :
     * <ul>
     *   <li>version supérieure à la version en vigueur : enregistrée, limites des compteurs ouverts mises à jour,
     *   événement {@link EntitlementsUpdated} publié ;</li>
     *   <li>même version : rien ne change (rejeu après une perte de réponse côté Odoo) ;</li>
     *   <li>version inférieure : ignorée et journalisée (message arrivé en retard, US-SYS-02).</li>
     * </ul>
     * Deux envois simultanés de la même version : la contrainte unique (tenant, version) en refuse un (409),
     * qu'Odoo rejoue ensuite et reçoit ALREADY_APPLIED.
     *
     * @throws org.saas.logisphere.shared.domain.NotFoundException tenant inconnu (404)
     * @throws DomainException statut, quota ou période invalide (422)
     */
    @Transactional
    public EntitlementSyncResult applyEntitlements(UUID tenantId, ApplyEntitlements command) {
        tenants.requireExists(tenantId);
        int received = command.entitlementVersion();
        Optional<SubscriptionEntitlement> current = entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenantId);
        if (current.isPresent()) {
            int applied = current.get().getEntitlementVersion();
            if (received == applied) {
                return new EntitlementSyncResult(tenantId, EntitlementSyncResult.ALREADY_APPLIED, received, applied);
            }
            if (received < applied) {
                log.warn("Droits Odoo ignorés pour le tenant {} : version {} reçue, version {} déjà appliquée",
                        tenantId, received, applied);
                return new EntitlementSyncResult(tenantId, EntitlementSyncResult.STALE_IGNORED, received, applied);
            }
        }
        EntitlementStatus status = entitlementStatus(command.status());
        if (command.validTo() != null && !command.validTo().isAfter(command.validFrom())) {
            throw new DomainException("La fin de validité doit être postérieure au début");
        }
        Map<String, Long> quotas = checkedQuotas(command.quotas());
        Instant now = clock.instant();
        SubscriptionEntitlement entitlement = entitlements.save(SubscriptionEntitlement.fromOdoo(tenantId,
                command.odooSubscriptionRef(), command.planCode(), received,
                JSON.writeValueAsString(new TreeMap<>(command.features() == null ? Map.of() : command.features())),
                JSON.writeValueAsString(quotas),
                command.validFrom(), command.validTo(), command.graceUntil(), status, now));
        // Les compteurs déjà ouverts prennent tout de suite la nouvelle limite (jauges à jour).
        counters.findAllByTenantIdAndPeriodEndGreaterThanEqualOrderByMetric(tenantId, today())
                .forEach(c -> c.changeLimit(quotas.get(quotaKey(c.getMetric()))));
        events.publishEvent(new EntitlementsUpdated(tenantId, entitlement.getPlanCode(), received, now));
        return new EntitlementSyncResult(tenantId, EntitlementSyncResult.APPLIED, received, received);
    }

    /**
     * Consommation du tenant comparée aux quotas, pour Odoo (US-LFA-11). Les cinq métriques sont renvoyées,
     * avec 0 consommé si aucun compteur n'existe encore pour la période en cours.
     */
    public TenantUsageView usageForOdoo(UUID tenantId) {
        tenants.requireExists(tenantId);
        Optional<SubscriptionEntitlement> current = entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenantId);
        String quotasJson = current.map(SubscriptionEntitlement::getQuotas).orElse(null);
        List<QuotaUsageView> quotas = Arrays.stream(UsageMetric.values())
                .map(m -> {
                    LocalDate start = periodStart(m);
                    long used = counters.findByTenantIdAndMetricAndPeriodStart(tenantId, m, start)
                            .map(UsageCounter::getUsedValue).orElse(0L);
                    Long limit = limitIn(quotasJson, m);
                    return new QuotaUsageView(m.name(), used, limit, percent(used, limit), start, periodEnd(m, start));
                })
                .toList();
        return new TenantUsageView(tenantId,
                current.map(SubscriptionEntitlement::getPlanCode).orElse(null),
                current.map(SubscriptionEntitlement::getEntitlementVersion).orElse(null),
                current.map(e -> e.getStatus().name()).orElse(null),
                quotas);
    }

    /**
     * Consomme {@code amount} unités du quota, ou lève {@link QuotaExceededException} (HTTP 403 QUOTA_EXCEEDED).
     * Appelé par les autres modules dans <b>leur</b> transaction : si leur création échoue ensuite, la
     * consommation est annulée avec elle.
     *
     * @param metric nom de la métrique (USERS, VEHICLES, SHIPMENTS, API_CALLS, AI_TOKENS)
     */
    @Transactional
    public void consume(UUID tenantId, String metric, long amount) {
        UsageMetric m = metric(metric);
        UsageCounter counter = currentCounter(tenantId, m);
        // La limite peut avoir changé depuis l'ouverture du compteur (nouvelle version des droits).
        counter.changeLimit(limitFor(tenantId, m));
        if (counters.tryConsume(counter.getId(), amount) == 0) {
            throw new QuotaExceededException(m.name(), counter.getLimitValue());
        }
    }

    /** Rend {@code amount} unités d'une métrique de stock (ex. véhicule archivé). Sans effet si déjà à zéro. */
    @Transactional
    public void release(UUID tenantId, String metric, long amount) {
        UsageMetric m = metric(metric);
        counters.findByTenantIdAndMetricAndPeriodStart(tenantId, m, periodStart(m))
                .ifPresent(c -> counters.tryRelease(c.getId(), amount));
    }

    /** Jauges de consommation des quotas en cours. Rôles : ADMIN, ACCOUNTANT (lecture). */

    /**
     * Demande de changement de formule (rôle ADMIN du tenant, tenant ACTIVE). Aucune modification locale des
     * droits : l'événement {@link PlanChangeRequested} part vers Odoo par l'outbox (même transaction) et le
     * commercial y répond en publiant de nouveaux droits versionnés.
     */
    @Transactional
    public PlanChangeRequestView requestPlanChange(UUID userId, UUID tenantId, PlanChangeRequest request) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        if (!tenants.isActive(tenantId)) {
            throw new ConflictException("TENANT_NOT_ACTIVE", "Le changement de formule n'est possible que pour un compte actif");
        }
        String current = entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenantId)
                .map(SubscriptionEntitlement::getPlanCode).orElse(null);
        String requested = request.requestedPlanCode().toUpperCase(Locale.ROOT);
        if (requested.equals(current)) {
            throw new DomainException("SAME_PLAN", "Cette formule est déjà la formule en cours");
        }
        Instant now = clock.instant();
        UUID requestId = Ids.newId();
        String comment = request.comment() == null || request.comment().isBlank() ? null : request.comment().strip();
        events.publishEvent(new PlanChangeRequested(requestId, tenantId, userId, current, requested, comment, now));
        return new PlanChangeRequestView(requestId, tenantId, current, requested, "SENT_TO_ODOO", now);
    }

    public List<QuotaUsageView> usage(UUID userId, UUID tenantId) {
        tenants.requireMembership(tenantId, userId, EmployeeRole.ACCOUNTANT);
        return counters.findAllByTenantIdAndPeriodEndGreaterThanEqualOrderByMetric(tenantId, today()).stream()
                .filter(c -> !c.getPeriodStart().isAfter(today()))
                .map(c -> new QuotaUsageView(c.getMetric().name(), c.getUsedValue(), c.getLimitValue(),
                        percent(c.getUsedValue(), c.getLimitValue()), c.getPeriodStart(), c.getPeriodEnd()))
                .toList();
    }

    // ---------------------------------------------------------------- Interne

    private UsageCounter currentCounter(UUID tenantId, UsageMetric metric) {
        LocalDate start = periodStart(metric);
        return counters.findByTenantIdAndMetricAndPeriodStart(tenantId, metric, start)
                .orElseGet(() -> counters.save(UsageCounter.open(tenantId, metric, start, periodEnd(metric, start),
                        limitFor(tenantId, metric))));
    }

    /** Limite lue dans le JSON des droits : {"users": 10, "vehicles": 5, "shipments_monthly": 500, ...}. */
    private Long limitFor(UUID tenantId, UsageMetric metric) {
        return limitIn(entitlements.findFirstByTenantIdOrderByEntitlementVersionDesc(tenantId)
                .map(SubscriptionEntitlement::getQuotas).orElse(null), metric);
    }

    /** Limite d'une métrique dans le JSON des quotas ; {@code null} (illimité) si absente ou sans droits. */
    private static Long limitIn(String quotasJson, UsageMetric metric) {
        if (quotasJson == null) {
            return null;
        }
        JsonNode node = JSON.readTree(quotasJson).get(quotaKey(metric));
        return node == null || node.isNull() ? null : node.asLong();
    }

    private static int percent(long used, Long limit) {
        return limit == null || limit == 0 ? 0 : (int) Math.min(100, used * 100 / limit);
    }

    /** Vérifie les clés et valeurs des quotas reçus d'Odoo ; renvoie une copie triée (JSON stable). */
    private static Map<String, Long> checkedQuotas(Map<String, Long> quotas) {
        Map<String, Long> checked = new TreeMap<>();
        if (quotas == null) {
            return checked;
        }
        quotas.forEach((key, value) -> {
            if (!QUOTA_KEYS.contains(key)) {
                throw new DomainException("Quota inconnu : " + key + " (attendu : " + new TreeSet<>(QUOTA_KEYS) + ")");
            }
            if (value != null && value < 0) {
                throw new DomainException("Quota négatif : " + key);
            }
            checked.put(key, value);
        });
        return checked;
    }

    private static EntitlementStatus entitlementStatus(String status) {
        try {
            return EntitlementStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new DomainException("Statut d'abonnement inconnu : " + status);
        }
    }

    private static String quotaKey(UsageMetric metric) {
        return switch (metric) {
            case USERS -> "users";
            case VEHICLES -> "vehicles";
            case SHIPMENTS -> "shipments_monthly";
            case API_CALLS -> "api_calls";
            case AI_TOKENS -> "ai_tokens";
        };
    }

    private static boolean isStock(UsageMetric metric) {
        return metric == UsageMetric.USERS || metric == UsageMetric.VEHICLES;
    }

    private LocalDate periodStart(UsageMetric metric) {
        return isStock(metric) ? STOCK_START : today().withDayOfMonth(1);
    }

    private static LocalDate periodEnd(UsageMetric metric, LocalDate start) {
        return isStock(metric) ? STOCK_END : start.plusMonths(1).minusDays(1);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static UsageMetric metric(String name) {
        try {
            return UsageMetric.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new DomainException("Métrique de quota inconnue : " + name);
        }
    }
}
