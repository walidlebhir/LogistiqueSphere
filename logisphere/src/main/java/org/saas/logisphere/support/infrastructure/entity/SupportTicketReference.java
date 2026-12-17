package org.saas.logisphere.support.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Lien local vers un ticket Odoo Helpdesk (Odoo reste propriétaire du ticket et de son statut).
 * Conserve le périmètre d'accès : auteur, tenant, réservation, expédition ou colis concernés.
 * <p>
 * Un ticket ouvert depuis LogiFlow reçoit d'abord un numéro provisoire ({@value #PROVISIONAL_PREFIX}…) ;
 * l'outbox transmet la demande à Odoo, puis {@link #confirmOdooTicket} enregistre le numéro définitif.
 */
@Entity
@Table(name = "support_ticket_reference", schema = "support")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupportTicketReference extends AuditableEntity {

    public static final String PROVISIONAL_PREFIX = "PENDING-";

    /** Numéro du ticket Odoo ; provisoire ({@value #PROVISIONAL_PREFIX}…) tant qu'Odoo n'a pas répondu. */
    @Column(name = "odoo_ticket_id", nullable = false, unique = true, length = 50)
    private String odooTicketId;

    @Column(name = "subject", length = 200, updatable = false)
    private String subject;

    @Column(name = "opened_by_user_id", nullable = false, updatable = false)
    private UUID openedByUserId;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Column(name = "booking_id", updatable = false)
    private UUID bookingId;

    @Column(name = "shipment_id", updatable = false)
    private UUID shipmentId;

    @Column(name = "parcel_id", updatable = false)
    private UUID parcelId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20, updatable = false)
    private TicketCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TicketStatus status;

    @Column(name = "last_synced_at", nullable = false)
    private Instant lastSyncedAt;

    private SupportTicketReference(String odooTicketId, UUID openedByUserId, TicketCategory category, UUID tenantId,
                                   UUID bookingId, UUID shipmentId, UUID parcelId, Instant syncedAt) {
        super(Ids.newId());
        this.odooTicketId = Objects.requireNonNull(odooTicketId, "odooTicketId");
        this.openedByUserId = Objects.requireNonNull(openedByUserId, "openedByUserId");
        this.category = Objects.requireNonNull(category, "category");
        this.tenantId = tenantId;
        this.bookingId = bookingId;
        this.shipmentId = shipmentId;
        this.parcelId = parcelId;
        this.status = TicketStatus.OPEN;
        this.lastSyncedAt = Objects.requireNonNull(syncedAt, "syncedAt");
    }

    public static SupportTicketReference link(String odooTicketId, UUID openedByUserId, TicketCategory category,
                                              UUID tenantId, UUID bookingId, UUID shipmentId, UUID parcelId,
                                              Instant syncedAt) {
        return new SupportTicketReference(odooTicketId, openedByUserId, category, tenantId, bookingId, shipmentId,
                parcelId, syncedAt);
    }

    /**
     * Ticket demandé depuis LogiFlow, pas encore créé dans Odoo : numéro provisoire unique, statut OPEN.
     */
    public static SupportTicketReference request(UUID openedByUserId, TicketCategory category, String subject,
                                                 UUID tenantId, UUID bookingId, UUID shipmentId, UUID parcelId,
                                                 Instant now) {
        SupportTicketReference ticket = new SupportTicketReference("tmp", openedByUserId, category, tenantId,
                bookingId, shipmentId, parcelId, now);
        ticket.odooTicketId = PROVISIONAL_PREFIX + ticket.getId();
        ticket.subject = subject;
        return ticket;
    }

    public boolean isProvisional() {
        return odooTicketId.startsWith(PROVISIONAL_PREFIX);
    }

    /**
     * Enregistre le numéro définitif renvoyé par Odoo. Rejouable : le même numéro une seconde fois ne change rien ;
     * un numéro différent pour un ticket déjà relié est une incohérence (conflit) et n'est jamais appliqué.
     *
     * @return {@code true} si le numéro vient d'être enregistré
     */
    public boolean confirmOdooTicket(String odooId, Instant at) {
        if (odooId == null || odooId.isBlank() || odooId.length() > 50 || odooId.startsWith(PROVISIONAL_PREFIX)) {
            throw new DomainException("Numéro de ticket Odoo invalide");
        }
        if (!isProvisional()) {
            if (odooTicketId.equals(odooId)) {
                return false;
            }
            throw new ConflictException("Ticket déjà relié au ticket Odoo " + odooTicketId);
        }
        this.odooTicketId = odooId;
        this.lastSyncedAt = Objects.requireNonNull(at);
        return true;
    }

    /** Applique le statut reçu d'Odoo ; une synchronisation plus ancienne que la dernière est ignorée. */
    public boolean applyOdooStatus(TicketStatus status, Instant syncedAt) {
        if (syncedAt.isBefore(lastSyncedAt)) {
            return false;
        }
        this.status = Objects.requireNonNull(status, "status");
        this.lastSyncedAt = syncedAt;
        return true;
    }
}
