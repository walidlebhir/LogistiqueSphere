package org.saas.logisphere.marketplace.infrastructure.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.shared.domain.TransportMode;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cycle de vie et conditions d'une offre de service (spec 05 US-COM-02/03, spec 12 US-LFA-05, US-ADM-06). */
class ServiceOfferTest {

    private static ServiceOffer draft() {
        return ServiceOffer.draft(UUID.randomUUID(), UUID.randomUUID(), "Express 24h", ServiceType.EXPRESS,
                TransportMode.ROAD, OfferScope.NATIONAL);
    }

    @Test
    @DisplayName("DRAFT → PENDING_VALIDATION → PUBLISHED → SUSPENDED → PUBLISHED")
    void lifecycle() {
        ServiceOffer offer = draft();
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.DRAFT);
        assertThat(offer.getAcceptanceMode()).isEqualTo(AcceptanceMode.MANUAL);
        assertThat(offer.getCurrency()).isEqualTo("MAD");
        offer.submitForValidation();
        offer.publish();
        assertThat(offer.isPublished()).isTrue();
        offer.suspend();
        offer.publish();
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.PUBLISHED);
    }

    @Test
    @DisplayName("Refus LogiFlow : motif obligatoire, retour en DRAFT ; impossible hors validation")
    void rejectionNeedsReason() {
        ServiceOffer offer = draft();
        assertThatThrownBy(() -> offer.rejectValidation("Pièce manquante"))
                .isInstanceOf(InvalidStateTransitionException.class);
        offer.submitForValidation();
        assertThatThrownBy(() -> offer.rejectValidation(" ")).isInstanceOf(DomainException.class);
        offer.rejectValidation("Autorisation ADR manquante");
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.DRAFT);
        assertThat(offer.getRejectionReason()).isEqualTo("Autorisation ADR manquante");
        offer.submitForValidation();
        assertThat(offer.getRejectionReason()).isNull();
    }

    @Test
    @DisplayName("Un brouillon ne peut pas être publié ni suspendu sans passer par la validation")
    void forbiddenTransitions() {
        ServiceOffer offer = draft();
        assertThatThrownBy(offer::publish).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(offer::suspend).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("COD : plafond seulement si le contre-remboursement est autorisé ; SLA entre 1 et 168 h")
    void codAndSla() {
        ServiceOffer offer = draft();
        offer.defineOptions(true, false, false);
        assertThatThrownBy(() -> offer.defineCashOnDelivery(new BigDecimal("5000"), "MAD"))
                .isInstanceOf(DomainException.class);
        offer.defineOptions(true, false, true);
        offer.defineCashOnDelivery(new BigDecimal("5000"), "MAD");
        assertThat(offer.getCodMaxAmount()).isEqualByComparingTo("5000.00");
        offer.defineOptions(true, false, false);
        assertThat(offer.getCodMaxAmount()).isNull();

        assertThatThrownBy(() -> offer.defineAcceptance(AcceptanceMode.AUTO, 0)).isInstanceOf(DomainException.class);
        offer.defineAcceptance(AcceptanceMode.AUTO, 4);
        assertThat(offer.getResponseSlaHours()).isEqualTo(4);
    }

    @Test
    @DisplayName("Limites et délais invalides refusés")
    void invalidTerms() {
        ServiceOffer offer = draft();
        assertThatThrownBy(() -> offer.defineLimits(BigDecimal.ZERO, null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> offer.defineTransitTime(3, 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> offer.rename(" ", ServiceType.STANDARD, TransportMode.ROAD, OfferScope.NATIONAL))
                .isInstanceOf(DomainException.class);
    }
}
