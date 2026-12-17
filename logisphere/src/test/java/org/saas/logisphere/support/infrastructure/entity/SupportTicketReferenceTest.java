package org.saas.logisphere.support.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Ticket demandé depuis LogiFlow : numéro provisoire puis numéro Odoo, synchronisation de statut versionnée. */
class SupportTicketReferenceTest {

    private static final Instant T0 = Instant.parse("2026-12-16T10:00:00Z");

    private static SupportTicketReference requested() {
        return SupportTicketReference.request(UUID.randomUUID(), TicketCategory.DELAY, "Colis en retard",
                null, null, null, null, T0);
    }

    @Test
    @DisplayName("Numéro provisoire unique tant qu'Odoo n'a pas répondu")
    void provisionalNumber() {
        SupportTicketReference t = requested();
        assertThat(t.isProvisional()).isTrue();
        assertThat(t.getOdooTicketId()).isEqualTo("PENDING-" + t.getId());
        assertThat(t.getStatus()).isEqualTo(TicketStatus.OPEN);
    }

    @Test
    @DisplayName("Confirmation Odoo rejouable ; un autre numéro est un conflit")
    void confirmIsIdempotent() {
        SupportTicketReference t = requested();
        assertThat(t.confirmOdooTicket("HD-0042", T0.plusSeconds(5))).isTrue();
        assertThat(t.confirmOdooTicket("HD-0042", T0.plusSeconds(9))).isFalse();
        assertThat(t.getOdooTicketId()).isEqualTo("HD-0042");
        assertThatThrownBy(() -> t.confirmOdooTicket("HD-0099", T0)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> requested().confirmOdooTicket(" ", T0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> requested().confirmOdooTicket("PENDING-x", T0)).isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("Statut Odoo : une mise à jour plus ancienne que la dernière est ignorée")
    void staleStatusIgnored() {
        SupportTicketReference t = requested();
        assertThat(t.applyOdooStatus(TicketStatus.IN_PROGRESS, T0.plusSeconds(60))).isTrue();
        assertThat(t.applyOdooStatus(TicketStatus.OPEN, T0.plusSeconds(30))).isFalse();
        assertThat(t.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
    }
}
