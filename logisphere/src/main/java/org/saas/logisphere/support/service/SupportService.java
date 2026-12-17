package org.saas.logisphere.support.service;

import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.support.dto.OpenTicketRequest;
import org.saas.logisphere.support.dto.SupportTicketCreated;
import org.saas.logisphere.support.dto.SupportTicketRequested;
import org.saas.logisphere.support.dto.SupportTicketView;
import org.saas.logisphere.support.dto.TicketStatusSyncResult;
import org.saas.logisphere.support.dto.TicketStatusUpdateRequest;
import org.saas.logisphere.support.infrastructure.entity.SupportTicketReference;
import org.saas.logisphere.support.infrastructure.entity.TicketCategory;
import org.saas.logisphere.support.infrastructure.entity.TicketStatus;
import org.saas.logisphere.support.infrastructure.repository.SupportTicketReferenceRepository;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Tickets de support (spéc. 15 §3, Odoo Helpdesk reste propriétaire des tickets).
 * <ul>
 *   <li>{@link #openTicket} : enregistre une référence locale provisoire et publie {@link SupportTicketRequested},
 *       écrit dans l'outbox dans la même transaction ; aucun appel réseau ici.</li>
 *   <li>{@link #linkOdooTicket} : appelé par odoointegration quand Odoo a créé le ticket (rejouable).</li>
 *   <li>{@link #applyOdooStatus} : statut envoyé par Odoo ({@code /internal/support-tickets}), versionné par date.</li>
 * </ul>
 */
@Service
@Transactional
public class SupportService {

    private static final Logger log = LoggerFactory.getLogger(SupportService.class);

    private final SupportTicketReferenceRepository tickets;
    private final TenantService tenants;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    SupportService(SupportTicketReferenceRepository tickets, TenantService tenants, ApplicationEventPublisher events,
                   Clock clock) {
        this.tickets = tickets;
        this.tenants = tenants;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Ouvre un ticket. Si un tenant est indiqué, l'utilisateur doit en être employé actif (sinon 404, RG-TR-12) :
     * un tenant_id envoyé par le client n'est jamais cru sans vérification.
     */
    public SupportTicketView openTicket(UUID userId, OpenTicketRequest request) {
        if (request.tenantId() != null) {
            tenants.requireMembership(request.tenantId(), userId, EmployeeRole.values());
        }
        Instant now = clock.instant();
        TicketCategory category = TicketCategory.valueOf(request.category());
        SupportTicketReference ticket = tickets.save(SupportTicketReference.request(userId, category,
                request.subject().strip(), request.tenantId(), request.bookingId(), request.shipmentId(),
                request.parcelId(), now));
        events.publishEvent(new SupportTicketRequested(ticket.getId(), userId, request.tenantId(), category.name(),
                request.subject().strip(), request.description().strip(), request.bookingId(), request.shipmentId(),
                request.parcelId(), now));
        return view(ticket);
    }

    @Transactional(readOnly = true)
    public List<SupportTicketView> listMyTickets(UUID userId) {
        return tickets.findAllByOpenedByUserIdOrderByCreatedAtDesc(userId).stream().map(SupportService::view).toList();
    }

    /** Un ticket d'un autre utilisateur répond 404 (on ne révèle pas son existence). */
    @Transactional(readOnly = true)
    public SupportTicketView getMyTicket(UUID userId, UUID ticketId) {
        return tickets.findById(ticketId)
                .filter(t -> t.getOpenedByUserId().equals(userId))
                .map(SupportService::view)
                .orElseThrow(() -> new NotFoundException("Ticket introuvable : " + ticketId));
    }

    // ---------------------------------------------------------------- Appelé par odoointegration / Odoo

    /**
     * Relie la référence locale au ticket créé dans Odoo. Rejouable (même numéro : sans effet) ; publie
     * {@link SupportTicketCreated} uniquement à la première liaison.
     */
    public void linkOdooTicket(UUID ticketReferenceId, String odooTicketId) {
        SupportTicketReference ticket = tickets.findById(ticketReferenceId)
                .orElseThrow(() -> new NotFoundException("Ticket introuvable : " + ticketReferenceId));
        Instant now = clock.instant();
        if (ticket.confirmOdooTicket(odooTicketId, now)) {
            events.publishEvent(new SupportTicketCreated(ticket.getId(), odooTicketId, now));
        }
    }

    /** Statut envoyé par Odoo ; une mise à jour plus ancienne que la dernière appliquée est ignorée. */
    public TicketStatusSyncResult applyOdooStatus(String odooTicketId, TicketStatusUpdateRequest request) {
        SupportTicketReference ticket = tickets.findByOdooTicketId(odooTicketId)
                .orElseThrow(() -> new NotFoundException("Ticket Odoo inconnu : " + odooTicketId));
        boolean applied = ticket.applyOdooStatus(TicketStatus.valueOf(request.status()), request.updatedAt());
        if (!applied) {
            log.info("Statut du ticket {} ignoré : mise à jour du {} plus ancienne que la dernière synchronisation",
                    odooTicketId, request.updatedAt());
        }
        return new TicketStatusSyncResult(odooTicketId, applied ? "APPLIED" : "STALE_IGNORED",
                ticket.getStatus().name());
    }

    private static SupportTicketView view(SupportTicketReference t) {
        return new SupportTicketView(t.getId(), t.isProvisional() ? null : t.getOdooTicketId(), !t.isProvisional(),
                t.getCategory().name(), t.getSubject(), t.getStatus().name(), t.getTenantId(), t.getBookingId(),
                t.getShipmentId(), t.getParcelId(), t.getCreatedAt(), t.getLastSyncedAt());
    }
}
