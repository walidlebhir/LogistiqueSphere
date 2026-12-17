package org.saas.logisphere.odoointegration.service;

import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxEvent;
import org.saas.logisphere.odoointegration.infrastructure.repository.OutboxEventRepository;
import org.saas.logisphere.payment.dto.PaymentCaptured;
import org.saas.logisphere.payment.dto.RefundCompleted;
import org.saas.logisphere.settlement.dto.CommissionCalculated;
import org.saas.logisphere.settlement.dto.SettlementReconciled;
import org.saas.logisphere.shared.web.CorrelationIdFilter;
import org.saas.logisphere.subscription.dto.PlanChangeRequested;
import org.saas.logisphere.support.dto.SupportTicketRequested;
import org.saas.logisphere.tenant.dto.TenantRegistered;
import org.saas.logisphere.tenant.dto.TenantStatusChanged;
import org.saas.logisphere.tenant.dto.TenantView;
import org.saas.logisphere.tenant.service.TenantService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Écriture de l'outbox Odoo (RG-TR-41, skill outbox-inbox §1) : chaque événement métier destiné à Odoo est
 * enregistré dans {@code odoointegration.outbox_event} <b>dans la même transaction</b> que le changement métier
 * ({@code BEFORE_COMMIT}). Si la transaction métier est annulée, aucune ligne n'est écrite ; si l'écriture de
 * l'outbox échoue, la transaction métier est annulée : jamais d'état métier sans son message, ni l'inverse.
 * {@code fallbackExecution} : un événement publié hors transaction est quand même enregistré (sa propre
 * transaction), plutôt que perdu silencieusement.
 * Aucun appel réseau ici : l'envoi est fait plus tard par le relais ({@link OdooIntegrationService#relayDue}).
 * <p>
 * Contrats envoyés (version 1, payload minimal, sans donnée sensible) :
 * <table>
 *   <tr><th>Type</th><th>Agrégat (ordre garanti)</th></tr>
 *   <tr><td>TenantRegistered, TenantResubmitted, PlanChangeRequested</td><td>TENANT / tenantId</td></tr>
 *   <tr><td>PaymentCaptured, RefundCompleted</td><td>PAYMENT / paymentId</td></tr>
 *   <tr><td>CommissionCalculated</td><td>COMMISSION / commissionId</td></tr>
 *   <tr><td>SettlementReconciled</td><td>SETTLEMENT / settlementId</td></tr>
 *   <tr><td>SupportTicketRequested</td><td>SUPPORT_TICKET / ticketReferenceId</td></tr>
 * </table>
 * Les autres changements de statut du tenant viennent d'Odoo lui-même : ils ne sont pas renvoyés (pas de boucle).
 */
@Component
class OdooIntegrationEventListener {

    static final int VERSION = 1;
    private static final Logger log = LoggerFactory.getLogger(OdooIntegrationEventListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OutboxEventRepository outbox;
    private final TenantService tenants;
    private final Clock clock;

    OdooIntegrationEventListener(OutboxEventRepository outbox, TenantService tenants, Clock clock) {
        this.outbox = outbox;
        this.tenants = tenants;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- Transporteurs (spéc. 12)

    /** Inscription depuis le site : Odoo crée le dossier transporteur à vérifier (US-LFA-02). */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(TenantRegistered event) {
        Map<String, Object> payload = tenantPayload(tenants.getTenantForOdoo(event.tenantId()));
        payload.put("adminUserId", event.adminUserId());
        append("TENANT", event.tenantId(), "TenantRegistered", payload);
    }

    /** Dossier corrigé puis resoumis par le transporteur (UNDER_REVIEW) : Odoo le remet en vérification. */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(TenantStatusChanged event) {
        if (!"UNDER_REVIEW".equals(event.newStatus())) {
            return;
        }
        Map<String, Object> payload = tenantPayload(tenants.getTenantForOdoo(event.tenantId()));
        payload.put("previousStatus", event.previousStatus());
        append("TENANT", event.tenantId(), "TenantResubmitted", payload);
    }

    /** Demande de changement de formule : à traiter par le commercial dans Odoo. */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(PlanChangeRequested event) {
        append("TENANT", event.tenantId(), "PlanChangeRequested", event);
    }

    // ---------------------------------------------------------------- Finance (spéc. 15 §2)

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(PaymentCaptured event) {
        append("PAYMENT", event.paymentId(), "PaymentCaptured", event);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(RefundCompleted event) {
        // Même agrégat que la capture : le remboursement n'arrive jamais dans Odoo avant le paiement.
        append("PAYMENT", event.paymentId(), "RefundCompleted", event);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(CommissionCalculated event) {
        append("COMMISSION", event.commissionId(), "CommissionCalculated", event);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(SettlementReconciled event) {
        append("SETTLEMENT", event.settlementId(), "SettlementReconciled", event);
    }

    // ---------------------------------------------------------------- Support (spéc. 15 §3)

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void on(SupportTicketRequested event) {
        append("SUPPORT_TICKET", event.ticketReferenceId(), "SupportTicketRequested", event);
    }

    // ---------------------------------------------------------------- Interne

    private void append(String aggregateType, UUID aggregateId, String eventType, Object payload) {
        String correlationId = CorrelationIdFilter.current().orElseGet(() -> UUID.randomUUID().toString());
        OutboxEvent saved = outbox.save(OutboxEvent.append(aggregateType, aggregateId, eventType, VERSION,
                JSON.writeValueAsString(payload), correlationId, clock.instant()));
        log.debug("Outbox Odoo : {} {} enregistré ({}), corrélation {}", eventType, aggregateId, saved.getId(),
                correlationId);
    }

    /** Données utiles au commercial / à la conformité, sans donnée personnelle superflue. */
    private static Map<String, Object> tenantPayload(TenantView tenant) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenant.id());
        payload.put("name", tenant.name());
        payload.put("status", tenant.status());
        payload.put("submittedAt", tenant.submittedAt());
        payload.put("defaultCurrency", tenant.defaultCurrency());
        payload.put("timezone", tenant.timezone());
        return payload;
    }
}
