package org.saas.logisphere.odoointegration.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cycle de vie d'une ligne d'outbox : backoff, plafond, DEAD, relance manuelle (temps fixe, sans attente). */
class OutboxEventTest {

    private static final Instant T0 = Instant.parse("2026-12-16T10:00:00Z");

    private static OutboxEvent pending() {
        return OutboxEvent.append("TENANT", UUID.randomUUID(), "TenantRegistered", 1, "{}", "corr-1", T0);
    }

    @Test
    @DisplayName("Nouvel événement : PENDING, dû immédiatement, corrélation conservée")
    void newEventIsDueNow() {
        OutboxEvent e = pending();
        assertThat(e.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(e.getNextAttemptAt()).isEqualTo(T0);
        assertThat(e.getCorrelationId()).isEqualTo("corr-1");
    }

    @Test
    @DisplayName("Skill outbox-inbox : backoff min(2^n × 5 s, 1 h) + gigue")
    void exponentialBackoffWithCap() {
        OutboxEvent e = pending();
        e.recordFailure("503", T0);
        assertThat(e.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(e.getNextAttemptAt()).isEqualTo(T0.plusSeconds(10));
        e.recordFailure("503", T0, 3);
        assertThat(e.getNextAttemptAt()).isEqualTo(T0.plusSeconds(20 + 3));
        assertThat(OutboxEvent.backoffSeconds(9)).isEqualTo(2560);
        assertThat(OutboxEvent.backoffSeconds(10)).isEqualTo(3600);
        assertThat(OutboxEvent.backoffSeconds(60)).isEqualTo(3600);
    }

    @Test
    @DisplayName("Au-delà de MAX_ATTEMPTS échecs : DEAD, plus aucun envoi automatique")
    void deadAfterMaxAttempts() {
        OutboxEvent e = pending();
        for (int i = 0; i < OutboxEvent.MAX_ATTEMPTS; i++) {
            e.recordFailure("Odoo injoignable", T0);
        }
        assertThat(e.getStatus()).isEqualTo(OutboxStatus.DEAD);
        assertThat(e.isFinal()).isTrue();
        assertThatThrownBy(() -> e.recordFailure("encore", T0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> e.lease(T0)).isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("Refus définitif (422) : DEAD immédiat ; relance manuelle → PENDING, compteur remis à zéro")
    void markDeadThenRetry() {
        OutboxEvent e = pending();
        e.markDead("422 payload invalide");
        assertThat(e.getStatus()).isEqualTo(OutboxStatus.DEAD);
        assertThat(e.getAttempts()).isEqualTo(1);

        e.retryNow(T0.plusSeconds(60));
        assertThat(e.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(e.getAttempts()).isZero();
        assertThat(e.getNextAttemptAt()).isEqualTo(T0.plusSeconds(60));
    }

    @Test
    @DisplayName("Un événement envoyé ne peut être ni relancé ni marqué DEAD ; l'erreur est tronquée à 500 caractères")
    void sentIsFinal() {
        OutboxEvent e = pending();
        e.recordFailure("x".repeat(800), T0);
        assertThat(e.getLastError()).hasSize(500);
        e.markSent(T0);
        assertThatThrownBy(() -> e.retryNow(T0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> e.markDead("non")).isInstanceOf(DomainException.class);
    }
}
