package org.saas.logisphere.odoointegration.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.odoointegration.config.OdooProperties;
import org.saas.logisphere.odoointegration.dto.RelayReport;
import org.saas.logisphere.odoointegration.infrastructure.client.OdooAck;
import org.saas.logisphere.odoointegration.infrastructure.client.OdooClient;
import org.saas.logisphere.odoointegration.infrastructure.client.OdooClientException;
import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxEvent;
import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxStatus;
import org.saas.logisphere.odoointegration.infrastructure.repository.OutboxEventRepository;
import org.saas.logisphere.settlement.service.SettlementService;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.support.service.SupportService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Relais de l'outbox avec un faux client Odoo et une horloge fixe : SENT et effets de l'accusé, échec transitoire
 * avec backoff, refus définitif → DEAD + alerte, accusé incohérent, un échec n'arrête pas le lot.
 */
class OdooIntegrationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OutboxEventRepository outbox = mock(OutboxEventRepository.class);
    private final OdooClient client = mock(OdooClient.class);
    private final SupportService support = mock(SupportService.class);
    private final SettlementService settlement = mock(SettlementService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private OdooIntegrationService service;

    @BeforeEach
    void setUp() {
        PlatformTransactionManager txm = mock(PlatformTransactionManager.class);
        when(txm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        OdooProperties props = new OdooProperties("http://odoo", "k", null, null, null, true, 10, Duration.ofMinutes(2));
        service = new OdooIntegrationService(outbox, client, props, support, settlement, events, meters,
                Clock.fixed(NOW, ZoneOffset.UTC), txm);
    }

    private OutboxEvent stored(String type, String payload) {
        OutboxEvent e = OutboxEvent.append("X", UUID.randomUUID(), type, 1, payload, "corr", NOW.minusSeconds(5));
        when(outbox.findById(e.getId())).thenReturn(Optional.of(e));
        return e;
    }

    private void due(OutboxEvent... batch) {
        when(outbox.lockDue(any(), anyInt())).thenReturn(List.of(batch));
    }

    @Test
    @DisplayName("Ticket : accusé Odoo → numéro relié au ticket local puis SENT")
    void ticketAckLinksOdooNumber() {
        OutboxEvent e = stored("SupportTicketRequested", "{\"subject\":\"Retard\"}");
        due(e);
        when(client.send(any())).thenReturn(new OdooAck(false, JSON.readTree("{\"odooTicketId\":\"HD-12\"}")));

        RelayReport report = service.relayDue();

        assertThat(report.sent()).isEqualTo(1);
        assertThat(e.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(e.getSentAt()).isEqualTo(NOW);
        verify(support).linkOdooTicket(e.getAggregateId(), "HD-12");
        assertThat(meters.counter("logisphere.odoo.outbox", "outcome", "sent", "type", "SupportTicketRequested").count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Commission : accusé Odoo → commission ACKNOWLEDGED")
    void commissionAck() {
        OutboxEvent e = stored("CommissionCalculated", "{}");
        due(e);
        when(client.send(any())).thenReturn(new OdooAck(true, JSON.createObjectNode()));

        service.relayDue();

        assertThat(e.getStatus()).isEqualTo(OutboxStatus.SENT);
        verify(settlement).acknowledgeCommission(e.getAggregateId());
    }

    @Test
    @DisplayName("Odoo indisponible : FAILED, backoff (10 s + gigue ≤ 2 s), pas d'alerte")
    void transientFailure() {
        OutboxEvent e = stored("TenantRegistered", "{}");
        due(e);
        when(client.send(any())).thenThrow(new OdooClientException("Odoo injoignable", 0, true, null));

        RelayReport report = service.relayDue();

        assertThat(report.failed()).isEqualTo(1);
        assertThat(e.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(e.getAttempts()).isEqualTo(1);
        assertThat(e.getNextAttemptAt()).isBetween(NOW.plusSeconds(10), NOW.plusSeconds(12));
        verify(events, never()).publishEvent(any(AuditRecord.class));
    }

    @Test
    @DisplayName("422 : DEAD immédiat + alerte (audit, métrique) ; le lot continue")
    void permanentFailureAlertsAndBatchContinues() {
        OutboxEvent bad = stored("PaymentCaptured", "{}");
        OutboxEvent good = stored("RefundCompleted", "{}");
        due(bad, good);
        when(client.send(any()))
                .thenThrow(new OdooClientException("Odoo a répondu 422 : montant invalide", 422, false, null))
                .thenReturn(new OdooAck(false, JSON.createObjectNode()));

        RelayReport report = service.relayDue();

        assertThat(report).isEqualTo(new RelayReport(1, 0, 1));
        assertThat(bad.getStatus()).isEqualTo(OutboxStatus.DEAD);
        assertThat(bad.getLastError()).contains("montant invalide");
        assertThat(good.getStatus()).isEqualTo(OutboxStatus.SENT);
        verify(events).publishEvent(any(AuditRecord.class));
        assertThat(meters.counter("logisphere.odoo.outbox", "outcome", "dead", "type", "PaymentCaptured").count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Accusé incohérent (ticket déjà relié à un autre numéro) : DEAD, le ticket n'est pas modifié")
    void inconsistentAck() {
        OutboxEvent e = stored("SupportTicketRequested", "{}");
        due(e);
        when(client.send(any())).thenReturn(new OdooAck(false, JSON.readTree("{\"odooTicketId\":\"HD-2\"}")));
        doThrow(new ConflictException("Ticket déjà relié au ticket Odoo HD-1"))
                .when(support).linkOdooTicket(e.getAggregateId(), "HD-2");

        service.relayDue();

        assertThat(e.getStatus()).isEqualTo(OutboxStatus.DEAD);
        assertThat(e.getLastError()).contains("HD-1");
    }

    @Test
    @DisplayName("Accusé de ticket sans numéro : contrat non respecté → DEAD")
    void ticketAckWithoutNumber() {
        OutboxEvent e = stored("SupportTicketRequested", "{}");
        due(e);
        when(client.send(any())).thenReturn(new OdooAck(false, JSON.createObjectNode()));

        service.relayDue();

        assertThat(e.getStatus()).isEqualTo(OutboxStatus.DEAD);
        verify(support, never()).linkOdooTicket(any(), any());
    }

    @Test
    @DisplayName("Rien à envoyer : aucun appel à Odoo")
    void nothingDue() {
        due();
        assertThat(service.relayDue().total()).isZero();
        verify(client, never()).send(any());
    }
}
