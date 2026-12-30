package org.saas.logisphere.booking.service;

import org.saas.logisphere.booking.dto.BookShipmentRequests;
import org.saas.logisphere.booking.dto.BookingCancelled;
import org.saas.logisphere.booking.dto.BookingConfirmed;
import org.saas.logisphere.booking.dto.BookingRequested;
import org.saas.logisphere.booking.dto.BookingView;
import org.saas.logisphere.booking.dto.CarrierBookingView;
import org.saas.logisphere.booking.dto.RejectBookingRequest;
import org.saas.logisphere.booking.dto.ShipmentPlan;
import org.saas.logisphere.booking.infrastructure.entity.Booking;
import org.saas.logisphere.booking.infrastructure.entity.BookingChannel;
import org.saas.logisphere.booking.infrastructure.entity.BookingStatus;
import org.saas.logisphere.booking.infrastructure.entity.PaymentMode;
import org.saas.logisphere.booking.infrastructure.entity.PickupMode;
import org.saas.logisphere.booking.infrastructure.repository.BookingRepository;
import org.saas.logisphere.customer.dto.BookableRequest;
import org.saas.logisphere.customer.dto.BusinessMember;
import org.saas.logisphere.customer.service.ShipmentRequestBookingService;
import org.saas.logisphere.marketplace.dto.OfferTerms;
import org.saas.logisphere.marketplace.service.OfferService;
import org.saas.logisphere.pricing.dto.IssuedQuote;
import org.saas.logisphere.pricing.dto.OfferEstimate;
import org.saas.logisphere.pricing.dto.ParcelSpec;
import org.saas.logisphere.pricing.dto.Place;
import org.saas.logisphere.pricing.dto.QuotePlan;
import org.saas.logisphere.pricing.service.PricingService;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.subscription.service.SubscriptionService;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.service.TenantService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Réservations (spec 03 US-B2B-04, spec 05 US-COM-08, spec 02 US-CLI-14, règles transverses §3.1).
 *
 * <h2>Réserver des demandes d'expédition prêtes</h2>
 * Une transaction courte, sans appel réseau, qui :
 * <ol>
 *   <li>verrouille les demandes READY de l'organisation <b>triées par identifiant</b> (module customer) ;</li>
 *   <li>consomme le quota SHIPMENTS du transporteur par UPDATE conditionnel atomique (RG-TR-50) ;</li>
 *   <li>chiffre chaque colis avec un plan de tarification préchargé (deux requêtes pour tout le lot), émet et
 *   accepte un devis figé (RG-TR-33/34) ;</li>
 *   <li>crée une réservation par demande : CONFIRMED tout de suite si l'offre est en acceptation automatique, sinon
 *   PENDING_ACCEPTANCE avec échéance SLA (ou PENDING_PAYMENT pour un paiement en ligne) ;</li>
 *   <li>passe les demandes en BOOKED. Les écritures partent en lots JDBC ({@code hibernate.jdbc.batch_size}).</li>
 * </ol>
 *
 * <h2>Ordre des verrous (pas d'interblocage)</h2>
 * Création : demandes → compteur de quota. Refus, annulation, expiration : réservation → demande → compteur.
 * La création ne verrouille jamais une réservation existante, et chaque chemin prend ses verrous dans un ordre fixe ;
 * les lots (création, acceptation) verrouillent leurs lignes triées par identifiant. Deux clics « Réserver »
 * simultanés : le second attend le verrou de la demande puis la trouve BOOKED (409), et l'index unique partiel
 * {@code uq_booking_active_shipment_request} garantit en dernier recours une seule réservation active par demande.
 */
@Service
@Transactional(readOnly = true)
public class BookingService {

    private static final EmployeeRole[] SALES = {EmployeeRole.ADMIN, EmployeeRole.SALES};
    private static final Set<String> REJECTION_REASONS = Set.of("ZONE_NOT_SERVED", "CAPACITY", "REFUSED_GOODS", "OTHER");
    static final String SLA_EXPIRED = "SLA_EXPIRED";
    private static final String SHIPMENTS = "SHIPMENTS";

    private final BookingRepository bookings;
    private final ShipmentRequestBookingService requests;
    private final OfferService offers;
    private final PricingService pricing;
    private final SubscriptionService subscriptions;
    private final TenantService tenants;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    BookingService(BookingRepository bookings, ShipmentRequestBookingService requests, OfferService offers,
                   PricingService pricing, SubscriptionService subscriptions, TenantService tenants,
                   ApplicationEventPublisher events, Clock clock) {
        this.bookings = bookings;
        this.requests = requests;
        this.offers = offers;
        this.pricing = pricing;
        this.subscriptions = subscriptions;
        this.tenants = tenants;
        this.events = events;
        this.clock = clock;
    }

    // ================================================================ Client professionnel (espace pro)

    /**
     * Compare les offres réservables pour une demande READY (US-B2B-04 CA3) : prix TTC de la moins chère à la plus
     * chère, puis offres indisponibles avec leur motif. Rien n'est enregistré. Si la demande impose un transporteur,
     * seules ses offres sont proposées. Quatre requêtes au total, quel que soit le nombre d'offres.
     */
    public List<OfferEstimate> compareOffers(UUID userId, UUID requestId) {
        BookableRequest request = requests.previewReadyRequest(userId, requestId);
        UUID imposed = "FIXED_CARRIER".equals(request.carrierStrategy()) ? request.carrierTenantId() : null;
        List<OfferTerms> candidates = offers.listBookableOffers(imposed);
        Map<UUID, OfferTerms> byId = new LinkedHashMap<>();
        candidates.forEach(o -> byId.put(o.id(), o));
        QuotePlan plan = pricing.plan(candidates, LocalDate.now(clock));
        return pricing.compare(plan, candidates, origin(request), destination(request), parcel(request, false, null))
                .stream()
                .map(e -> e.available() ? withBookingRules(e, request, byId.get(e.offerId())) : e)
                .toList();
    }

    /** Réserve une ou plusieurs demandes READY chez l'offre choisie (une réservation par demande). */
    @Transactional
    public List<BookingView> bookShipmentRequests(UUID userId, BookShipmentRequests command) {
        BusinessMember member = requests.requireMember(userId);
        OfferTerms offer = offers.findBookableOffer(command.offerId())
                .orElseThrow(() -> new NotFoundException("Offre indisponible"));
        PickupMode pickupMode = pickupMode(command.pickupMode(), offer);
        PaymentMode paymentMode = paymentMode(command.paymentMode());
        Instant now = clock.instant();
        validateSlot(command.pickupSlotStart(), command.pickupSlotEnd(), now);

        // 1. Verrous des demandes (triées par id) puis 2. quota du transporteur : toujours dans cet ordre.
        List<BookableRequest> locked = requests.lockReadyRequests(userId, command.requestIds());
        locked.forEach(r -> checkCompatibility(r, offer));
        subscriptions.consume(offer.tenantId(), SHIPMENTS, locked.size());

        // 3. Tarification : un seul chargement des grilles et des zones pour tout le lot.
        LocalDate pickupDay = command.pickupSlotStart() == null ? null
                : LocalDate.ofInstant(command.pickupSlotStart(), ZoneOffset.UTC);
        QuotePlan plan = pricing.plan(List.of(offer), LocalDate.now(clock));
        Instant dueAt = now.plus(Duration.ofHours(offer.responseSlaHours()));

        List<Booking> created = new ArrayList<>(locked.size());
        Map<UUID, UUID> bookingByRequest = new LinkedHashMap<>();
        for (BookableRequest request : locked) {
            IssuedQuote quote = pricing.issueAcceptedQuote(plan, offer, origin(request), destination(request),
                    parcel(request, command.insured(), pickupDay), member.customerId());
            UUID recipientAddressId = requests.snapshotRecipientAddress(request);
            Booking booking = Booking.fromShipmentRequest(new Booking.NewBooking(BookingChannel.MARKETPLACE,
                            member.customerId(), offer.tenantId(), request.sender().addressId(), recipientAddressId,
                            pickupMode, command.pickupSlotStart(), command.pickupSlotEnd(),
                            blankToNull(command.instructions()), null),
                    new Booking.ShipmentRequestLink(member.organizationId(), request.requestId(), offer.id(),
                            paymentMode, snapshot(request, offer, command.insured()).toJson(), cod(request)),
                    now);
            booking.attachQuote(quote.quoteId(), new Money(quote.breakdown().total(), quote.breakdown().currency()),
                    quote.snapshotJson(), null);
            booking.submit(dueAt);
            if (offer.autoAccept() && booking.getStatus() == BookingStatus.PENDING_ACCEPTANCE) {
                booking.confirm(now, Booking.newTrackingNumber());
            }
            created.add(booking);
            bookingByRequest.put(request.requestId(), booking.getId());
        }
        bookings.saveAll(created);
        requests.markBooked(member.organizationId(), bookingByRequest);

        for (Booking b : created) {
            if (b.getStatus() == BookingStatus.CONFIRMED) {
                publishConfirmed(b, now);
            } else if (b.getStatus() == BookingStatus.PENDING_ACCEPTANCE) {
                events.publishEvent(new BookingRequested(b.getId(), b.getTenantId(), b.getCustomerId(),
                        b.getReference(), b.getAcceptanceDueAt(), now));
            }
        }
        events.publishEvent(new AuditRecord(offer.tenantId(), userId, "BOOKINGS_CREATED", "SERVICE_OFFER", offer.id(),
                Map.of("organizationId", member.organizationId(), "count", created.size(),
                        "autoAccepted", offer.autoAccept())));
        return created.stream().map(BookingService::customerView).toList();
    }

    /** Réservations de l'organisation (tous membres, RG-B2B-01), les plus récentes d'abord. */
    public PageResponse<BookingView> listForOrganization(UUID userId, String status, int page, int size) {
        BusinessMember member = requests.requireMember(userId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.of(bookings.findForOrganization(member.organizationId(), status(status), pageable),
                BookingService::customerView);
    }

    /** Same scope for the customer tracking list and detail: organization OR individual owner. */
    public org.saas.logisphere.booking.dto.AuthorizedTrackingBooking trackingBooking(UUID userId, UUID bookingId) {
        var scope = requests.trackingScope(userId);
        var found = scope.organizationId() == null
                ? bookings.findByCustomerIdAndOrganizationIdIsNullAndId(scope.customerId(), bookingId)
                : bookings.findByOrganizationIdAndId(scope.organizationId(), bookingId);
        var b = found.filter(value -> value.getStatus() == BookingStatus.CONFIRMED && value.getTrackingNumber() != null)
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        String name = BookingSnapshot.read(b.getParcelSnapshot()).carrierName();
        if (name == null || name.isBlank()) name = tenants.namesForAuthorizedBookings(Set.of(b.getTenantId())).get(b.getTenantId());
        return new org.saas.logisphere.booking.dto.AuthorizedTrackingBooking(b.getId(), b.getTenantId(), b.getTrackingNumber(), name);
    }

    /** Internal projection for an already-validated shipment; no booking/contact data leaves this module. */
    public String trackingCarrierName(UUID tenantId, UUID bookingId, String trackingNumber) {
        var b = bookings.findByTenantIdAndId(tenantId, bookingId)
                .filter(value -> trackingNumber.equals(value.getTrackingNumber()))
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        String name = BookingSnapshot.read(b.getParcelSnapshot()).carrierName();
        return name == null || name.isBlank() ? tenants.namesForAuthorizedBookings(Set.of(tenantId)).get(tenantId) : name;
    }

    public PageResponse<org.saas.logisphere.booking.dto.TrackingBookingItem> trackingBookings(UUID userId, int page, int size) {
        var scope = requests.trackingScope(userId);
        var pageable = PageRequest.of(Math.max(0, page), PageResponse.clampSize(size), Sort.by(Sort.Direction.DESC, "confirmedAt", "id"));
        var found = scope.organizationId() == null
                ? bookings.findAllByCustomerIdAndOrganizationIdIsNullAndStatusAndTrackingNumberIsNotNull(scope.customerId(), BookingStatus.CONFIRMED, pageable)
                : bookings.findAllByOrganizationIdAndStatusAndTrackingNumberIsNotNull(scope.organizationId(), BookingStatus.CONFIRMED, pageable);
        var namesByBooking = new LinkedHashMap<UUID, String>();
        var missingTenantIds = new java.util.HashSet<UUID>();
        for (var b : found.getContent()) {
            String name = BookingSnapshot.read(b.getParcelSnapshot()).carrierName();
            if (name == null || name.isBlank()) missingTenantIds.add(b.getTenantId());
            else namesByBooking.put(b.getId(), name);
        }
        var fallback = tenants.namesForAuthorizedBookings(missingTenantIds);
        return PageResponse.of(found, b -> new org.saas.logisphere.booking.dto.TrackingBookingItem(b.getId(), b.getTrackingNumber(),
                namesByBooking.getOrDefault(b.getId(), fallback.get(b.getTenantId())), b.getConfirmedAt()));
    }

    public BookingView getForOrganization(UUID userId, UUID bookingId) {
        BusinessMember member = requests.requireMember(userId);
        return customerView(requireOrganizationBooking(member, bookingId));
    }

    /**
     * Annulation par le client (US-CLI-14) : possible tant que le transporteur n'a pas confirmé (QUOTED,
     * PENDING_PAYMENT, PENDING_ACCEPTANCE) ; la demande redevient READY. Après confirmation, l'annulation suit les
     * conditions du transporteur (frais) et passe par lui : 409.
     */
    @Transactional
    public BookingView cancelForOrganization(UUID userId, UUID bookingId, Long expectedVersion) {
        BusinessMember member = requests.requireMember(userId);
        Booking booking = requireOrganizationBooking(member, bookingId);
        requireVersion(booking, expectedVersion);
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new ConflictException("BOOKING_ALREADY_CONFIRMED",
                    "Réservation déjà confirmée : contactez le transporteur pour l'annuler");
        }
        Instant now = clock.instant();
        booking.cancel("CUSTOMER_CANCELLED", now);
        releaseAfterEnd(booking, "CUSTOMER_CANCELLED", now);
        events.publishEvent(AuditRecord.of(booking.getTenantId(), userId, "BOOKING_CANCELLED", "BOOKING",
                booking.getId()));
        return customerView(booking);
    }

    // ================================================================ Transporteur (file des demandes, US-COM-08)

    /** Demandes du transporteur ; PENDING_ACCEPTANCE triées par échéance SLA (CA1), les autres par date. */
    public PageResponse<CarrierBookingView> listForCarrier(UUID userId, UUID tenantId, String status, int page,
                                                           int size) {
        tenants.requireMembership(tenantId, userId, SALES);
        BookingStatus wanted = status(status);
        Sort sort = wanted == BookingStatus.PENDING_ACCEPTANCE
                ? Sort.by(Sort.Order.asc("acceptanceDueAt"), Sort.Order.asc("createdAt"))
                : Sort.by(Sort.Direction.DESC, "createdAt");
        Pageable pageable = PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size), sort);
        return PageResponse.of(wanted == null ? bookings.findAllByTenantId(tenantId, pageable)
                : bookings.findAllByTenantIdAndStatus(tenantId, wanted, pageable), BookingService::carrierView);
    }

    public CarrierBookingView getForCarrier(UUID userId, UUID tenantId, UUID bookingId) {
        tenants.requireMembership(tenantId, userId, SALES);
        return carrierView(requireTenantBooking(tenantId, bookingId));
    }

    /** Accepter (CA3) : CONFIRMED, numéro de suivi, création atomique de l'expédition par shipment avant commit. */
    @Transactional
    public CarrierBookingView accept(UUID userId, UUID tenantId, UUID bookingId, Long expectedVersion) {
        tenants.requireMembership(tenantId, userId, SALES);
        Booking booking = requireTenantBooking(tenantId, bookingId);
        requireVersion(booking, expectedVersion);
        Instant now = clock.instant();
        booking.confirm(now, Booking.newTrackingNumber());
        publishConfirmed(booking, now);
        events.publishEvent(AuditRecord.of(tenantId, userId, "BOOKING_ACCEPTED", "BOOKING", booking.getId()));
        return carrierView(booking);
    }

    /** Acceptation en lot (CA5) : verrous pris dans l'ordre des identifiants, tout ou rien. */
    @Transactional
    public List<CarrierBookingView> acceptAll(UUID userId, UUID tenantId, List<UUID> bookingIds) {
        tenants.requireMembership(tenantId, userId, SALES);
        Set<UUID> ids = Set.copyOf(bookingIds);
        List<Booking> locked = bookings.lockAllByTenant(tenantId, ids);
        if (locked.size() != ids.size()) {
            throw new NotFoundException("Réservation introuvable");
        }
        Instant now = clock.instant();
        for (Booking booking : locked) {
            booking.confirm(now, Booking.newTrackingNumber());
            publishConfirmed(booking, now);
        }
        events.publishEvent(new AuditRecord(tenantId, userId, "BOOKINGS_ACCEPTED", "BOOKING", null,
                Map.of("count", locked.size())));
        return locked.stream().map(BookingService::carrierView).toList();
    }

    /** Refuser (CA4) : motif obligatoire, REJECTED, la demande du client redevient READY, quota rendu. */
    @Transactional
    public CarrierBookingView reject(UUID userId, UUID tenantId, UUID bookingId, RejectBookingRequest request) {
        tenants.requireMembership(tenantId, userId, SALES);
        Booking booking = requireTenantBooking(tenantId, bookingId);
        requireVersion(booking, request.version());
        String reason = rejectionReason(request);
        Instant now = clock.instant();
        booking.reject(reason, now);
        releaseAfterEnd(booking, reason, now);
        events.publishEvent(new AuditRecord(tenantId, userId, "BOOKING_REJECTED", "BOOKING", booking.getId(),
                Map.of("reason", request.reason().strip().toUpperCase(Locale.ROOT))));
        return carrierView(booking);
    }

    // ================================================================ Système

    /**
     * Refus automatique des demandes sans réponse à l'échéance (US-ADM-06 CA2). Un lot par transaction, lignes prises
     * avec {@code SKIP LOCKED} : une demande en cours de traitement par un commercial n'est pas attendue.
     *
     * @return nombre de réservations refusées
     */
    @Transactional
    public int expireOverdue(int limit) {
        Instant now = clock.instant();
        List<Booking> overdue = bookings.lockOverdue(now, limit);
        for (Booking booking : overdue) {
            booking.reject(SLA_EXPIRED, now);
            releaseAfterEnd(booking, SLA_EXPIRED, now);
            events.publishEvent(AuditRecord.of(booking.getTenantId(), null, "BOOKING_SLA_EXPIRED", "BOOKING",
                    booking.getId()));
        }
        return overdue.size();
    }

    // ================================================================ Interne

    private void publishConfirmed(Booking booking, Instant now) {
        events.publishEvent(new BookingConfirmed(booking.getId(), booking.getTenantId(), booking.getCustomerId(),
                booking.getTotalAmount(), booking.getCurrency(), now, shipmentPlan(booking)));
    }

    /** Fin de réservation (refus, annulation, expiration) : demande libérée, quota rendu, événement. */
    private void releaseAfterEnd(Booking booking, String reason, Instant now) {
        if (booking.isFromShipmentRequest()) {
            requests.releaseRequest(booking.getOrganizationId(), booking.getShipmentRequestId(), booking.getId());
            subscriptions.release(booking.getTenantId(), SHIPMENTS, 1);
        }
        events.publishEvent(new BookingCancelled(booking.getId(), booking.getTenantId(), reason, now,
                booking.getStatus().name()));
    }

    static ShipmentPlan shipmentPlan(Booking b) {
        BookingSnapshot s = BookingSnapshot.read(b.getParcelSnapshot());
        if (s.weightKg() == null) {
            return null;
        }
        return new ShipmentPlan(b.getTrackingNumber(), b.getSenderAddressId(), b.getRecipientAddressId(),
                s.international(), b.getCodAmount(), b.getCodCurrency(), s.weightKg(), s.lengthCm(), s.widthCm(),
                s.heightCm(), s.contents(), s.declaredValue(), s.currency(), false,
                new ShipmentPlan.PlanningDetails(b.getPickupMode().name(), b.getPickupSlotStart(),
                        b.getPickupSlotEnd(), b.getServiceOfferId(), s.offerName(), s.serviceType(),
                        s.transportMode(), s.scope(), s.deliveryProofMethod(), s.originCity(),
                        s.originCountry(), s.destinationCity(), s.destinationCountry(), s.maxDeliveryAttempts()));
    }

    /**
     * Frontière interne shipment : verrouille la réservation confirmée pour sérialiser les relectures
     * de BookingConfirmed. Le snapshot reste celui de la réservation.
     */
    @Transactional
    public ShipmentPlan lockConfirmedShipmentPlan(UUID tenantId, UUID bookingId) {
        return bookings.lockAllByTenant(tenantId, Set.of(bookingId)).stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .findFirst().map(BookingService::shipmentPlan).orElse(null);
    }

    /** Caller has verified a started pickup assigned to the driver; no arbitrary address IDs. */
    @Transactional(readOnly = true)
    public org.saas.logisphere.booking.dto.PickupContact pickupContact(UUID tenantId, UUID bookingId, UUID originId) {
        Booking b = requireTenantBooking(tenantId, bookingId);
        if (b.getStatus() != BookingStatus.CONFIRMED || !b.getSenderAddressId().equals(originId)) {
            throw new NotFoundException("Adresse de collecte introuvable");
        }
        var a = requests.pickupAddress(b.getOrganizationId(), b.getCustomerId(), originId);
        return new org.saas.logisphere.booking.dto.PickupContact(a.contactName(), a.contactPhone(), a.line1(),
                a.line2(), a.city(), a.postalCode(), a.countryCode());
    }

    @Transactional(readOnly = true)
    public org.saas.logisphere.booking.dto.DeliveryDestination deliveryDestination(UUID tenantId, UUID bookingId, UUID addressId) {
        Booking b = requireTenantBooking(tenantId, bookingId);
        if (b.getStatus() != BookingStatus.CONFIRMED || !b.getRecipientAddressId().equals(addressId))
            throw new NotFoundException("Adresse de livraison introuvable");
        return requests.deliveryAddress(b.getOrganizationId(), b.getCustomerId(), addressId)
                .map(a -> new org.saas.logisphere.booking.dto.DeliveryDestination(addressId, a.contactPhone(), a.latitude(), a.longitude()))
                .orElse(new org.saas.logisphere.booking.dto.DeliveryDestination(addressId, null, null, null));
    }

    private Booking requireTenantBooking(UUID tenantId, UUID bookingId) {
        return bookings.findByTenantIdAndId(tenantId, bookingId)
                .orElseThrow(() -> new NotFoundException("Réservation introuvable"));
    }

    private Booking requireOrganizationBooking(BusinessMember member, UUID bookingId) {
        return bookings.findByOrganizationIdAndId(member.organizationId(), bookingId)
                .orElseThrow(() -> new NotFoundException("Réservation introuvable"));
    }

    private static void requireVersion(Booking booking, Long expectedVersion) {
        if (expectedVersion != null && !expectedVersion.equals(booking.getVersion())) {
            throw new ConflictException("STALE_VERSION", "La réservation a été modifiée entre-temps ; rechargez");
        }
    }

    /** Règles de réservation qui ne relèvent pas du prix : transporteur imposé, COD autorisé et plafonné. */
    static void checkCompatibility(BookableRequest r, OfferTerms offer) {
        String problem = incompatibility(r, offer);
        if (problem != null) {
            throw new DomainException(problem, "La demande " + r.orderReference() + " ne peut pas être réservée "
                    + "avec l'offre « " + offer.name() + " » : " + switch (problem) {
                        case "CARRIER_IMPOSED" -> "un autre transporteur est imposé";
                        case "COD_NOT_ALLOWED" -> "le paiement à la livraison n'est pas proposé";
                        case "COD_LIMIT_EXCEEDED" -> "montant à encaisser supérieur au plafond de l'offre";
                        default -> "devise du contre-remboursement différente de celle de l'offre";
                    });
        }
    }

    static String incompatibility(BookableRequest r, OfferTerms offer) {
        if ("FIXED_CARRIER".equals(r.carrierStrategy()) && !offer.tenantId().equals(r.carrierTenantId())) {
            return "CARRIER_IMPOSED";
        }
        if (r.hasCashOnDelivery()) {
            if (!offer.codAllowed()) {
                return "COD_NOT_ALLOWED";
            }
            if (!offer.currency().equals(r.currency())) {
                return "COD_CURRENCY";
            }
            if (offer.codMaxAmount() != null && r.codAmount().compareTo(offer.codMaxAmount()) > 0) {
                return "COD_LIMIT_EXCEEDED";
            }
        }
        return null;
    }

    /** Une offre chiffrée mais incompatible avec la demande (COD, transporteur imposé) devient indisponible. */
    private static OfferEstimate withBookingRules(OfferEstimate e, BookableRequest request, OfferTerms terms) {
        String problem = terms == null ? null : incompatibility(request, terms);
        return problem == null ? e : new OfferEstimate(e.offerId(), e.offerName(), e.carrierId(), e.carrierTenantId(),
                e.carrierName(), e.serviceType(), e.transportMode(), e.estimatedDaysMin(), e.estimatedDaysMax(),
                e.homePickup(), e.relayDropoff(), e.codAllowed(), e.autoAccept(), null, problem);
    }

    private static PickupMode pickupMode(String value, OfferTerms offer) {
        PickupMode mode;
        try {
            mode = PickupMode.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new DomainException("INVALID_PICKUP_MODE", "Mode de remise invalide");
        }
        if ((mode == PickupMode.HOME_PICKUP && !offer.homePickup())
                || (mode == PickupMode.RELAY_DROPOFF && !offer.relayDropoff())) {
            throw new DomainException("PICKUP_MODE_NOT_OFFERED", "Ce mode de remise n'est pas proposé par l'offre");
        }
        return mode;
    }

    private static PaymentMode paymentMode(String value) {
        if (value == null || value.isBlank()) {
            return PaymentMode.ON_ACCOUNT;
        }
        try {
            return PaymentMode.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new DomainException("INVALID_PAYMENT_MODE", "Mode de règlement invalide");
        }
    }

    private static void validateSlot(Instant start, Instant end, Instant now) {
        if ((start == null) != (end == null)) {
            throw new DomainException("INVALID_PICKUP_SLOT", "Créneau de collecte incomplet");
        }
        if (start != null && (!end.isAfter(start) || start.isBefore(now))) {
            throw new DomainException("INVALID_PICKUP_SLOT", "Créneau de collecte invalide ou passé");
        }
    }

    private static String rejectionReason(RejectBookingRequest request) {
        String code = request.reason().strip().toUpperCase(Locale.ROOT);
        if (!REJECTION_REASONS.contains(code)) {
            throw new DomainException("INVALID_REJECTION_REASON", "Motif de refus invalide");
        }
        String comment = blankToNull(request.comment());
        if ("OTHER".equals(code) && comment == null) {
            throw new DomainException("REASON_REQUIRED", "Précisez le motif du refus");
        }
        return comment == null ? code : code + " : " + comment;
    }

    private static BookingStatus status(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return BookingStatus.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new DomainException("INVALID_STATUS", "Statut invalide");
        }
    }

    private static Place origin(BookableRequest r) {
        return new Place(r.sender().city(), r.sender().region(), r.sender().postalCode(), r.sender().countryCode());
    }

    private static Place destination(BookableRequest r) {
        return new Place(r.city(), null, r.postalCode(), r.countryCode());
    }

    private static ParcelSpec parcel(BookableRequest r, boolean insured, LocalDate pickupDay) {
        return new ParcelSpec(r.weightKg(), r.lengthCm(), r.widthCm(), r.heightCm(), false, r.declaredValue(),
                insured, pickupDay);
    }

    private static Money cod(BookableRequest r) {
        return r.hasCashOnDelivery() ? new Money(r.codAmount(), r.currency()) : null;
    }

    private static BookingSnapshot snapshot(BookableRequest r, OfferTerms offer, boolean insured) {
        return new BookingSnapshot(r.orderReference(), offer.carrierName(), offer.name(), offer.serviceType(),
                offer.estimatedDaysMin(), offer.estimatedDaysMax(), r.sender().city(), r.sender().countryCode(),
                r.city(), r.postalCode(), r.countryCode(), r.recipientName(), r.weightKg(), r.lengthCm(),
                r.widthCm(), r.heightCm(), r.contents(), r.declaredValue(), r.currency(), insured,
                offer.transportMode(), offer.scope(),
                // US-DRV-08: signature par défaut; seuil OTP non configuré, valeur positive exclue.
                !r.hasCashOnDelivery() && (r.declaredValue() == null || r.declaredValue().signum() == 0)
                        ? "SIGNATURE" : null, offer.maxDeliveryAttempts());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    static BookingView customerView(Booking b) {
        BookingSnapshot s = BookingSnapshot.read(b.getParcelSnapshot());
        return new BookingView(b.getId(), b.getReference(), b.getStatus().name(), b.getChannel().name(),
                b.getShipmentRequestId(), s.orderReference(), b.getTenantId(), s.carrierName(), b.getServiceOfferId(),
                s.offerName(), b.getPickupMode().name(), b.getPickupSlotStart(), b.getPickupSlotEnd(), s.originCity(),
                s.destinationCity(), s.recipientName(), s.weightKg(), b.getTotalAmount(), b.getCurrency(),
                b.getCodAmount(), b.getPaymentMode() == null ? null : b.getPaymentMode().name(),
                b.getTrackingNumber(), b.getRejectionReason(), b.getAcceptanceDueAt(), b.getCreatedAt(),
                b.getConfirmedAt(), b.getVersion());
    }

    static CarrierBookingView carrierView(Booking b) {
        BookingSnapshot s = BookingSnapshot.read(b.getParcelSnapshot());
        return new CarrierBookingView(b.getId(), b.getReference(), b.getStatus().name(), b.getChannel().name(),
                b.getServiceOfferId(), s.offerName(), b.getPickupMode().name(), b.getPickupSlotStart(),
                b.getPickupSlotEnd(), b.getInstructions(), s.originCity(), s.destinationCity(),
                s.destinationPostalCode(), s.recipientName(), s.weightKg(), s.lengthCm(), s.widthCm(), s.heightCm(),
                s.contents(), s.declaredValue(), b.getTotalAmount(), b.getCurrency(), b.getCodAmount(),
                b.getPaymentMode() == null ? null : b.getPaymentMode().name(), b.getTrackingNumber(),
                b.getRejectionReason(), b.getAcceptanceDueAt(), b.getCreatedAt(), b.getConfirmedAt(), b.getVersion());
    }
}
