package org.saas.logisphere.odoointegration.service;

import io.micrometer.core.instrument.MeterRegistry;
import org.saas.logisphere.odoointegration.config.OdooProperties;
import org.saas.logisphere.odoointegration.dto.OutboxEventView;
import org.saas.logisphere.odoointegration.dto.OutboxStats;
import org.saas.logisphere.odoointegration.dto.RelayReport;
import org.saas.logisphere.odoointegration.infrastructure.client.OdooAck;
import org.saas.logisphere.odoointegration.infrastructure.client.OdooClient;
import org.saas.logisphere.odoointegration.infrastructure.client.OdooClientException;
import org.saas.logisphere.odoointegration.infrastructure.client.OdooEnvelope;
import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxEvent;
import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxStatus;
import org.saas.logisphere.odoointegration.infrastructure.repository.OutboxEventRepository;
import org.saas.logisphere.settlement.service.SettlementService;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.support.service.SupportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Relais de l'outbox Spring Boot → Odoo et supervision (spéc. 15, RG-TR-41/43/44, skill outbox-inbox §2).
 * <p>
 * Déroulé d'un passage ({@link #relayDue}) :
 * <ol>
 *   <li>transaction courte : réserver les événements dus ({@code FOR UPDATE SKIP LOCKED}, ordre par agrégat) et
 *       poser un bail, pour qu'aucune autre instance ne les envoie en même temps ;</li>
 *   <li>pour chacun, appel HTTP à Odoo <b>hors transaction</b> ;</li>
 *   <li>transaction courte : effets de l'accusé (numéro du ticket Odoo, commission acquittée) puis SENT ;
 *       en cas d'échec transitoire : backoff exponentiel avec gigue, DEAD au-delà de
 *       {@link OutboxEvent#MAX_ATTEMPTS} essais ; refus définitif (400/422) : DEAD immédiat.</li>
 * </ol>
 * Un passage DEAD lève une alerte : log ERROR, métrique {@code logisphere.odoo.outbox{outcome=dead}} et trace
 * d'audit. Relance manuelle par {@link #retry} après correction.
 * <p>
 * Envoi « au moins une fois » : si l'instance s'arrête après l'appel mais avant SENT, l'événement est renvoyé à
 * la fin du bail ; Odoo le déduplique par {@code eventId} et renvoie le même résultat.
 */
@Service
public class OdooIntegrationService {

    private static final Logger log = LoggerFactory.getLogger(OdooIntegrationService.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int MAX_LIST = 200;

    private final OutboxEventRepository outbox;
    private final OdooClient client;
    private final OdooProperties properties;
    private final SupportService support;
    private final SettlementService settlement;
    private final ApplicationEventPublisher events;
    private final MeterRegistry meters;
    private final Clock clock;
    private final TransactionTemplate tx;

    OdooIntegrationService(OutboxEventRepository outbox, OdooClient client, OdooProperties properties,
                           SupportService support, SettlementService settlement, ApplicationEventPublisher events,
                           MeterRegistry meters, Clock clock, PlatformTransactionManager transactionManager) {
        this.outbox = outbox;
        this.client = client;
        this.properties = properties;
        this.support = support;
        this.settlement = settlement;
        this.events = events;
        this.meters = meters;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ---------------------------------------------------------------- Relais

    /**
     * Envoie les événements dus. Ne lève jamais d'exception pour un événement en échec : chaque échec est
     * enregistré sur sa ligne et n'empêche pas l'envoi des suivants.
     */
    public RelayReport relayDue() {
        Instant now = clock.instant();
        List<UUID> batch = tx.execute(status -> {
            List<OutboxEvent> due = outbox.lockDue(now, properties.batchSize());
            due.forEach(e -> e.lease(now.plus(properties.lease())));
            return due.stream().map(OutboxEvent::getId).toList();
        });
        if (batch == null || batch.isEmpty()) {
            return RelayReport.empty();
        }
        int sent = 0;
        int failed = 0;
        int dead = 0;
        for (UUID id : batch) {
            switch (deliver(id)) {
                case SENT -> sent++;
                case DEAD -> dead++;
                default -> failed++;
            }
        }
        if (failed + dead > 0) {
            log.warn("Outbox Odoo : {} envoyé(s), {} en échec (réessai programmé), {} DEAD", sent, failed, dead);
        } else {
            log.debug("Outbox Odoo : {} événement(s) envoyé(s)", sent);
        }
        return new RelayReport(sent, failed, dead);
    }

    /** Envoie un événement réservé et enregistre le résultat. Renvoie le statut final de la ligne. */
    OutboxStatus deliver(UUID eventId) {
        OdooEnvelope envelope = tx.execute(status -> envelope(outbox.findById(eventId).orElseThrow()));
        if (envelope == null) {
            return OutboxStatus.FAILED;
        }
        if (envelope.correlationId() != null) {
            MDC.put("correlationId", envelope.correlationId());
        }
        try {
            OdooAck ack;
            try {
                ack = client.send(envelope);
            } catch (OdooClientException e) {
                return recordFailure(eventId, e.getMessage(), e.retryable());
            }
            try {
                return tx.execute(status -> onAcknowledged(eventId, envelope, ack));
            } catch (DomainException e) {
                // Réponse Odoo incohérente avec l'état local (ex. ticket déjà relié à un autre numéro) : à examiner.
                return recordFailure(eventId, "Accusé Odoo refusé : " + e.getMessage(), !(e instanceof ConflictException));
            } catch (RuntimeException e) {
                log.error("Outbox Odoo : erreur locale après l'accusé de {} ({})", eventId, envelope.eventType(), e);
                return recordFailure(eventId, "Erreur locale après l'accusé Odoo : " + e.getClass().getSimpleName(), true);
            }
        } catch (RuntimeException e) {
            // Erreur inattendue (sérialisation, base) : l'événement reste réservé puis sera repris à la fin du bail.
            log.error("Outbox Odoo : échec inattendu de l'envoi de {}", eventId, e);
            return OutboxStatus.FAILED;
        } finally {
            MDC.remove("correlationId");
        }
    }

    private OdooEnvelope envelope(OutboxEvent e) {
        if (e.isFinal()) {
            return null;
        }
        return new OdooEnvelope(e.getId(), e.getEventType(), e.getEventVersion(), e.getAggregateType(),
                e.getAggregateId(), e.getCreatedAt(), e.getCorrelationId(), JSON.readTree(e.getPayload()));
    }

    /** Effets locaux de l'accusé Odoo puis SENT, dans la même transaction (rejouable si elle échoue). */
    private OutboxStatus onAcknowledged(UUID eventId, OdooEnvelope envelope, OdooAck ack) {
        OutboxEvent event = outbox.findById(eventId).orElseThrow();
        if (event.isFinal()) {
            return event.getStatus();
        }
        switch (envelope.eventType()) {
            case "SupportTicketRequested" -> {
                String odooTicketId = ack.text("odooTicketId");
                if (odooTicketId == null || odooTicketId.isBlank()) {
                    throw new ConflictException("Odoo n'a pas renvoyé de numéro de ticket (odooTicketId)");
                }
                support.linkOdooTicket(envelope.aggregateId(), odooTicketId);
            }
            case "CommissionCalculated" -> settlement.acknowledgeCommission(envelope.aggregateId());
            default -> { /* simple accusé de réception */ }
        }
        event.markSent(clock.instant());
        count("sent", envelope.eventType());
        log.info("Outbox Odoo : {} {} envoyé{}", envelope.eventType(), envelope.aggregateId(),
                ack.duplicate() ? " (déjà reçu par Odoo)" : "");
        return OutboxStatus.SENT;
    }

    private OutboxStatus recordFailure(UUID eventId, String error, boolean retryable) {
        OutboxStatus result = tx.execute(status -> {
            OutboxEvent event = outbox.findById(eventId).orElseThrow();
            if (event.isFinal()) {
                return event.getStatus();
            }
            Instant now = clock.instant();
            if (retryable) {
                long backoff = OutboxEvent.backoffSeconds(event.getAttempts() + 1);
                event.recordFailure(error, now, ThreadLocalRandom.current().nextLong(0, backoff / 5 + 1));
            } else {
                event.markDead(error);
            }
            if (event.getStatus() == OutboxStatus.DEAD) {
                alertDead(event);
            } else {
                count("failed", event.getEventType());
                log.warn("Outbox Odoo : échec {} de {} {} ({}), prochain essai à {}", event.getAttempts(),
                        event.getEventType(), event.getAggregateId(), error, event.getNextAttemptAt());
            }
            return event.getStatus();
        });
        return result == null ? OutboxStatus.FAILED : result;
    }

    /** Alerte : log ERROR (supervision), métrique et trace d'audit dans la même transaction que le passage DEAD. */
    private void alertDead(OutboxEvent event) {
        count("dead", event.getEventType());
        log.error("ALERTE outbox Odoo : {} {} (événement {}) passé DEAD après {} essai(s) : {}", event.getEventType(),
                event.getAggregateId(), event.getId(), event.getAttempts(), event.getLastError());
        events.publishEvent(new AuditRecord(null, null, "ODOO_OUTBOX_DEAD", "OUTBOX_EVENT", event.getId(),
                Map.of("eventType", event.getEventType(), "attempts", event.getAttempts())));
    }

    private void count(String outcome, String eventType) {
        meters.counter("logisphere.odoo.outbox", "outcome", outcome, "type", eventType).increment();
    }

    // ---------------------------------------------------------------- Supervision (/internal/odoo)

    @Transactional(readOnly = true)
    public List<OutboxEventView> listOutbox(String status, int limit) {
        PageRequest page = PageRequest.of(0, Math.max(1, Math.min(limit, MAX_LIST)));
        List<OutboxEvent> rows = status == null || status.isBlank()
                ? outbox.findAllByOrderByCreatedAtDesc(page)
                : outbox.findByStatusOrderByCreatedAtDesc(parseStatus(status), page);
        return rows.stream().map(OdooIntegrationService::view).toList();
    }

    @Transactional(readOnly = true)
    public OutboxStats stats() {
        return new OutboxStats(outbox.countByStatus(OutboxStatus.PENDING), outbox.countByStatus(OutboxStatus.FAILED),
                outbox.countByStatus(OutboxStatus.DEAD), outbox.countByStatus(OutboxStatus.SENT));
    }

    /** Relance manuelle d'un événement DEAD ou en échec (après correction côté Odoo). 409 s'il est déjà envoyé. */
    @Transactional
    public OutboxEventView retry(UUID eventId) {
        OutboxEvent event = outbox.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Événement d'outbox introuvable : " + eventId));
        if (event.getStatus() == OutboxStatus.SENT) {
            throw new ConflictException("Événement déjà envoyé à Odoo");
        }
        event.retryNow(clock.instant());
        log.info("Outbox Odoo : relance manuelle de {} ({})", eventId, event.getEventType());
        return view(event);
    }

    private static OutboxStatus parseStatus(String status) {
        try {
            return OutboxStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new DomainException("INVALID_STATUS", "Statut inconnu : " + status + " (PENDING, FAILED, DEAD, SENT)");
        }
    }

    private static OutboxEventView view(OutboxEvent e) {
        return new OutboxEventView(e.getId(), e.getEventType(), e.getEventVersion(), e.getAggregateType(),
                e.getAggregateId(), e.getStatus().name(), e.getAttempts(), e.getNextAttemptAt(), e.getLastError(),
                e.getCreatedAt(), e.getSentAt(), e.getCorrelationId());
    }
}
