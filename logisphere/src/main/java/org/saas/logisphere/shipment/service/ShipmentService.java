package org.saas.logisphere.shipment.service;

import org.saas.logisphere.booking.dto.ShipmentPlan;
import org.saas.logisphere.booking.service.BookingService;
import org.saas.logisphere.shared.web.PageResponse;
import org.saas.logisphere.shipment.dto.PickupPlanningView;
import org.saas.logisphere.shipment.dto.PickupPlanningFilter;
import org.saas.logisphere.shipment.dto.PickupAgencyAssignmentView;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shipment.infrastructure.entity.Shipment;
import org.saas.logisphere.shipment.infrastructure.entity.ShipmentStatus;
import org.saas.logisphere.shipment.dto.LinkedPickup;
import org.saas.logisphere.shared.domain.TransportMode;
import org.saas.logisphere.shipment.infrastructure.repository.ShipmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/**
 * Expéditions : création à la confirmation d'une réservation (spec 05 US-COM-08 CA3) ; incidents dans
 * {@link IncidentService}.
 */
@Service
@Transactional(readOnly = true)
public class ShipmentService {

    private static final Logger LOG = LoggerFactory.getLogger(ShipmentService.class);

    private final ShipmentRepository shipments;
    private final Clock clock;

    private final BookingService bookings;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final GuestTrackingLinks guestLinks;
    private final org.saas.logisphere.shipment.infrastructure.repository.ProofOfDeliveryRepository deliveryProofs;

    ShipmentService(ShipmentRepository shipments, BookingService bookings, Clock clock,
            org.saas.logisphere.shipment.infrastructure.repository.ProofOfDeliveryRepository deliveryProofs, org.springframework.context.ApplicationEventPublisher events, GuestTrackingLinks guestLinks) {
        this.events = events;
        this.guestLinks = guestLinks;
        this.deliveryProofs = deliveryProofs;
        this.bookings = bookings;
        this.shipments = shipments;
        this.clock = clock;
    }

    /** Internal read boundary; Dispatch establishes the role and agency scope before calling. */
    public PageResponse<org.saas.logisphere.shipment.dto.ShipmentOperationsSummary> operations(
            UUID tenantId, UUID agencyScope, String tracking, int page, int size) {
        return PageResponse.of(shipments.findOperations(tenantId, agencyScope, tracking == null ? "" : tracking.trim(),
                PageRequest.of(Math.max(0, page), PageResponse.clampSize(size))), Function.identity());
    }

    public org.saas.logisphere.shipment.dto.ShipmentOperationsDetails operationsDetail(
            UUID tenantId, UUID agencyScope, UUID shipmentId) {
        var s = shipments.findByTenantIdAndId(tenantId, shipmentId)
                .filter(sh -> agencyScope == null || agencyScope.equals(sh.getAgencyId()))
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        var summary = new org.saas.logisphere.shipment.dto.ShipmentOperationsSummary(s.getId(), s.getTrackingNumber(),
                s.getStatus().name(), s.getAgencyId(), s.getOriginCity(), s.getDestinationCity(),
                s.getParcels().size(), s.getCreatedAt(), s.getUpdatedAt());
        var parcels = s.getParcels().stream().map(p -> new org.saas.logisphere.shipment.dto.ShipmentOperationsDetails.ParcelView(
                p.getId(), p.getBarcode(), p.getStatus().name())).toList();
        var segments = s.getLegs().stream().map(l -> new org.saas.logisphere.shipment.dto.ShipmentOperationsDetails.SegmentView(
                l.getId(), l.getSequence(), l.getTransportMode().name(), l.getStatus().name(),
                l.getPlannedDeparture(), l.getPlannedArrival(), l.getActualDeparture(), l.getActualArrival())).toList();
        var pod = deliveryProofs.findByShipmentId(shipmentId)
                .filter(p -> p.getMissionId() != null && p.getSignatureDocumentId() != null)
                .map(p -> new org.saas.logisphere.shipment.dto.ShipmentOperationsDetails.DeliveryProofRef(
                        p.getMissionId(), p.getSignatureDocumentId())).orElse(null);
        return new org.saas.logisphere.shipment.dto.ShipmentOperationsDetails(summary, parcels, segments, pod);
    }

    /**
     * Crée l'expédition et son colis au numéro de suivi attribué par la réservation. Idempotent (RG-TR-40) : un
     * événement rejoué retrouve l'expédition par son numéro de suivi (unique) et ne crée rien.
     *
     * @return vrai si l'expédition a été créée
     */
    @Transactional
    public boolean createForConfirmedBooking(UUID bookingId, UUID tenantId) {
        ShipmentPlan plan = bookings.lockConfirmedShipmentPlan(tenantId, bookingId);
        if (plan == null || plan.trackingNumber() == null) {
            return false;
        }
        if (shipments.existsByTenantIdAndBookingIdAndTrackingNumber(tenantId, bookingId, plan.trackingNumber())) {
            return false;
        }
        Money cod = plan.codAmount() == null ? null : new Money(plan.codAmount(), plan.codCurrency());
        Shipment shipment = Shipment.createForBooking(bookingId, tenantId, plan.trackingNumber(),
                plan.senderAddressId(), plan.recipientAddressId(), plan.international(), cod, clock.instant());
        Money declared = plan.declaredValue() == null || plan.currency() == null ? null
                : new Money(plan.declaredValue(), plan.currency());
        shipment.addParcel(plan.weightKg(), plan.lengthCm(), plan.widthCm(), plan.heightCm(), plan.contents(),
                declared, plan.fragile(), false);
        if (plan.planning() != null) {
            var planning = plan.planning();
            shipment.recordDeliveryAttemptLimit(planning.maxDeliveryAttempts());
            shipment.recordPickupPlanning(planning.offerId(), planning.offerName(), planning.serviceType(), planning.originCity(),
                    planning.destinationCity(), planning.pickupSlotStart(), planning.pickupSlotEnd(),
                    plan.eligibleForPickupPlanning());
        }
        shipments.save(shipment);
        String phone = plan.recipientAddressId() == null ? null
                : bookings.deliveryDestination(tenantId, bookingId, plan.recipientAddressId()).phone();
        events.publishEvent(new org.saas.logisphere.shipment.dto.GuestTrackingNoticeRequested(
                tenantId, shipment.getId(), phone, clock.instant()));
        LOG.debug("Expédition {} créée pour la réservation {}", plan.trackingNumber(), bookingId);
        return true;
    }

    public org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot customerTracking(UUID userId, UUID bookingId) {
        var booking = bookings.trackingBooking(userId, bookingId);
        var shipment = shipments.findByTrackingNumber(booking.trackingNumber())
                .filter(s -> bookingId.equals(s.getBookingId()) && booking.tenantId().equals(s.getTenantId()))
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        return customerTrackingSnapshot(shipment, booking.carrierName());
    }

    public java.util.Optional<org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot> guestTracking(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return java.util.Optional.empty();
        return shipments.findByGuestTrackingToken(token).filter(s -> s.guestTrackingActiveAt(clock.instant()))
                .map(s -> customerTrackingSnapshot(s, bookings.trackingCarrierName(s.getTenantId(), s.getBookingId(), s.getTrackingNumber())));
    }

    public org.saas.logisphere.shipment.dto.GuestTrackingLinkView guestTrackingLink(UUID userId, UUID bookingId) {
        var b = bookings.trackingBooking(userId, bookingId);
        var shipment = shipments.findByTrackingNumber(b.trackingNumber())
                .filter(s -> bookingId.equals(s.getBookingId()) && b.tenantId().equals(s.getTenantId()))
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        return guestLinks.view(shipment, clock.instant());
    }

    @Transactional
    public org.saas.logisphere.shipment.dto.GuestTrackingLinkView revokeGuestTracking(UUID userId, UUID bookingId) {
        var b = bookings.trackingBooking(userId, bookingId);
        var shipment = shipments.lockForLabel(b.tenantId(), bookingId, b.trackingNumber())
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        shipment.revokeGuestTracking(clock.instant());
        return guestLinks.view(shipment, clock.instant());
    }

    /** Internal trusted transactional notification relay. */
    public java.util.Optional<String> guestTrackingNoticeLink(UUID tenantId, UUID shipmentId) {
        return shipments.findByTenantIdAndId(tenantId, shipmentId).filter(s -> s.guestTrackingActiveAt(clock.instant()))
                .map(guestLinks::url);
    }

    private org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot customerTrackingSnapshot(Shipment shipment, String carrierName) {
        var parcels = shipment.getParcels().stream().map(p -> new org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot.ParcelView(
                p.getBarcode(), p.getStatus().name())).toList();
        var proof = shipment.getStatus() == ShipmentStatus.DELIVERED ? deliveryProofs.findByShipmentId(shipment.getId())
                .map(p -> new org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot.DeliveryProof(p.getMethod().name(), p.getDeliveredAt()))
                .orElse(null) : null;
        return new org.saas.logisphere.shipment.dto.CustomerTrackingSnapshot(trackingSnapshot(shipment), carrierName, parcels, proof);
    }

    /** Public lookup by exact globally unique tracking number; caller maps only the public projection. */
    public java.util.Optional<org.saas.logisphere.shipment.dto.TrackingShipmentSnapshot> publicTracking(String trackingNumber) {
        return shipments.findByTrackingNumber(trackingNumber).map(ShipmentService::trackingSnapshot);
    }

    private static org.saas.logisphere.shipment.dto.TrackingShipmentSnapshot trackingSnapshot(Shipment s) {
        return new org.saas.logisphere.shipment.dto.TrackingShipmentSnapshot(s.getId(), s.getTrackingNumber(),
                s.getStatus().name(), s.getOriginCity(), s.getDestinationCity(), s.getEstimatedDeliveryAt());
    }

    /** Business customer sees only shipment state after the booking's organization ownership is checked. */
    public org.saas.logisphere.shipment.dto.BusinessShipmentStatus businessShipmentStatus(UUID userId, UUID bookingId) {
        var booking = bookings.getForOrganization(userId, bookingId);
        var status = shipments.findAllByBookingId(bookingId).stream()
                .filter(s -> booking.tenantId().equals(s.getTenantId()) && Objects.equals(booking.trackingNumber(), s.getTrackingNumber()))
                .findFirst().map(s -> s.getStatus().name()).orElse(null);
        return new org.saas.logisphere.shipment.dto.BusinessShipmentStatus(bookingId, status);
    }

    /** Interface publique du module pour dispatch : tenant et périmètre vérifiés par son service d'accès. */
    public PageResponse<PickupPlanningView> pickupPlanning(UUID tenantId, PickupPlanningFilter filter,
                                                          List<UUID> activeParcelIds, int page, int size) {
        return PageResponse.of(shipments.findPickupPlanning(tenantId, filter.agencyId(), activeParcelIds.toArray(UUID[]::new),
                filter.status() == null ? null : filter.status().name(), filter.unassigned(), filter.zone(), filter.offer(),
                filter.fromInclusive(), filter.toExclusive(),
                PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size))), Function.identity());
    }

    /** L'appelant dispatch a vérifié le rôle, le périmètre et l'agence active ; shipment possède l'agrégat. */
    @Transactional
    public PickupAgencyAssignmentView assignPickupAgency(UUID tenantId, UUID shipmentId, UUID agencyId,
                                                        Long expectedVersion, List<UUID> activePickupParcelIds) {

        var shipment = shipments.findByTenantIdAndId(tenantId, shipmentId)
                .orElseThrow(() -> new NotFoundException("Expédition introuvable"));
        if (!Objects.equals(shipment.getVersion(), expectedVersion)) {
            throw new ConflictException("STALE_VERSION", "L'expédition a été modifiée entre-temps ; rechargez");
        }
        if (shipment.getParcels().stream().anyMatch(p -> activePickupParcelIds.contains(p.getId()))) {
            throw new ConflictException("PICKUP_NOT_ASSIGNABLE", "Une mission de collecte est déjà active");
        }
        shipment.assignPickupAgency(agencyId);
        shipments.flush();
        return new PickupAgencyAssignmentView(shipmentId, agencyId, shipment.getVersion());
    }

    /** Le verrou reste détenu jusqu'au commit de la mission dans dispatch. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public LinkedPickup prepareLinkedPickup(UUID tenantId, UUID shipmentId, UUID agencyScope, Long version) {
        var shipment = shipments.lockByTenantIdAndId(tenantId, shipmentId)
                .orElseThrow(() -> new NotFoundException("Expédition introuvable"));
        if (agencyScope != null && !agencyScope.equals(shipment.getAgencyId())) {
            throw new NotFoundException("Expédition introuvable");
        }
        if (!Objects.equals(shipment.getVersion(), version)) {
            throw new ConflictException("STALE_VERSION", "L'expédition a été modifiée ; rechargez");
        }
        if (shipment.getAgencyId() == null || !shipment.isPickupPlanningEligible() || !awaitingPickup(shipment.getStatus())
                || shipment.getParcels().size() != 1 || !awaitingPickup(shipment.getParcels().getFirst().getStatus())
                || shipment.getOriginAddressId() == null || shipment.getDestinationAddressId() == null) {
            throw new ConflictException("PICKUP_NOT_PLANNABLE", "Collecte indisponible pour la planification");
        }
        var legs = shipment.getLegs();
        var leg = legs.isEmpty() ? shipment.planLeg(tenantId, TransportMode.ROAD, null, null,
                shipment.getOriginAddressId(), shipment.getDestinationAddressId(), null, null) : legs.getFirst();
        if (shipment.getLegs().size() != 1 || !tenantId.equals(leg.getOperatorTenantId())
                || leg.getTransportMode() != TransportMode.ROAD || leg.getFromHubId() != null || leg.getToHubId() != null
                || !Objects.equals(leg.getFromAddressId(), shipment.getOriginAddressId())
                || !Objects.equals(leg.getToAddressId(), shipment.getDestinationAddressId())) {
            throw new ConflictException("PICKUP_NOT_PLANNABLE", "Segment direct incompatible");
        }
        return new LinkedPickup(shipment.getAgencyId(), shipment.getParcels().getFirst().getId(), leg.getId(),
                shipment.getTrackingNumber());
    }

    /** Lock the shipment shared with planning before changing a linked pickup. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.PickupAssignmentRequirements lockUncollectedPickup(
            UUID tenantId, UUID agencyId, UUID legId, UUID parcelId) {
        var id = shipments.findIdByTenantAndParcel(tenantId, parcelId)
                .orElseThrow(() -> new NotFoundException("Colis introuvable"));
        var shipment = shipments.lockByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        if (!Objects.equals(agencyId, shipment.getAgencyId()) || shipment.getParcels().size() != 1
                || shipment.getLegs().stream().noneMatch(l -> l.getId().equals(legId)
                    && tenantId.equals(l.getOperatorTenantId()))) {
            throw new ConflictException("PICKUP_NOT_AVAILABLE", "Lien de collecte incompatible");
        }
        var parcel = shipment.getParcels().getFirst();
        if (!parcel.getId().equals(parcelId) || !awaitingPickup(shipment.getStatus())
                || !awaitingPickup(parcel.getStatus())) {
            throw new ConflictException("PICKUP_NOT_AVAILABLE", "Colis deja collecte ou indisponible");
        }
        java.math.BigDecimal volume = parcel.getLengthCm() != null && parcel.getWidthCm() != null
                && parcel.getHeightCm() != null
                ? parcel.getLengthCm().multiply(parcel.getWidthCm()).multiply(parcel.getHeightCm()).movePointLeft(6)
                : null;
        return new org.saas.logisphere.shipment.dto.PickupAssignmentRequirements(
                parcel.getWeightKg(), volume, parcel.isFragile(), parcel.isRegulated());
    }

    /** Direct, collected, single-parcel shipment. No change of custody while planning delivery. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.PickupAssignmentRequirements lockCollectedDirectDelivery(
            UUID tenantId, UUID agencyId, UUID legId, UUID parcelId) {
        var shipment = requireCollectedDirectDelivery(tenantId, agencyId, legId, parcelId);
        var parcel = shipment.getParcels().getFirst();
        java.math.BigDecimal volume = parcel.getLengthCm() != null && parcel.getWidthCm() != null && parcel.getHeightCm() != null
                ? parcel.getLengthCm().multiply(parcel.getWidthCm()).multiply(parcel.getHeightCm()).movePointLeft(6) : null;
        return new org.saas.logisphere.shipment.dto.PickupAssignmentRequirements(
                parcel.getWeightKg(), volume, parcel.isFragile(), parcel.isRegulated());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.PickupAssignmentRequirements lockFailedDirectDelivery(UUID tenantId, UUID agencyId,
            UUID legId, UUID parcelId) {
        var shipment = requireDirectDelivery(tenantId, agencyId, legId, parcelId, ShipmentStatus.DELIVERY_FAILED);
        requireDeliveryEligibility(shipment);
        var parcel = shipment.getParcels().getFirst();
        java.math.BigDecimal volume = parcel.getLengthCm() != null && parcel.getWidthCm() != null && parcel.getHeightCm() != null
                ? parcel.getLengthCm().multiply(parcel.getWidthCm()).multiply(parcel.getHeightCm()).movePointLeft(6) : null;
        return new org.saas.logisphere.shipment.dto.PickupAssignmentRequirements(parcel.getWeightKg(), volume, parcel.isFragile(), parcel.isRegulated());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.VerifiedPickup loadDirectDelivery(UUID tenantId, UUID agencyId,
            UUID legId, UUID parcelId, String barcode, java.time.Instant occurredAt, boolean retry) {
        var shipment = requireDirectDelivery(tenantId, agencyId, legId, parcelId, retry ? ShipmentStatus.DELIVERY_FAILED : ShipmentStatus.PICKED_UP);
        requireDeliveryEligibility(shipment);
        if (!shipment.getParcels().getFirst().getBarcode().equals(barcode)) {
            throw new org.saas.logisphere.shared.domain.DomainException("PICKUP_BARCODE_MISMATCH", "Le code ne correspond pas au colis attendu");
        }
        if (!retry) shipment.changeStatus(ShipmentStatus.IN_TRANSIT, occurredAt);
        shipments.flush();
        return new org.saas.logisphere.shipment.dto.VerifiedPickup(shipment.getId(), parcelId, legId);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.DeliveryFact departDirectDelivery(UUID tenantId, UUID agencyId, UUID legId,
            UUID parcelId, java.time.Instant occurredAt, boolean retry) {
        var shipment = requireDirectDelivery(tenantId, agencyId, legId, parcelId, retry ? ShipmentStatus.DELIVERY_FAILED : ShipmentStatus.IN_TRANSIT);
        requireDeliveryEligibility(shipment);
        var destination = bookings.deliveryDestination(tenantId, shipment.getBookingId(), shipment.getDestinationAddressId());
        shipment.changeStatus(ShipmentStatus.OUT_FOR_DELIVERY, occurredAt);
        shipments.flush();
        return new org.saas.logisphere.shipment.dto.DeliveryFact(shipment.getId(), parcelId, legId,
                destination.addressId(), destination.phone(), shipment.getTrackingNumber());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.DeliveryFact completeDirectDelivery(UUID tenantId, UUID agencyId, UUID legId,
            UUID parcelId, UUID missionId, String barcode, String recipientName, UUID signatureId,
            java.time.Instant occurredAt, java.math.BigDecimal latitude, java.math.BigDecimal longitude, String justification) {
        var shipment = requireDirectDelivery(tenantId, agencyId, legId, parcelId, ShipmentStatus.OUT_FOR_DELIVERY);
        requireDeliveryEligibility(shipment);
        if (!shipment.getParcels().getFirst().getBarcode().equals(barcode))
            throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_BARCODE_MISMATCH", "Code colis incorrect");
        var destination = bookings.deliveryDestination(tenantId, shipment.getBookingId(), shipment.getDestinationAddressId());
        if ((latitude == null) != (longitude == null))
            throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_LOCATION_INVALID", "Coordonnees incompletes");
        var location = latitude == null ? null : new org.saas.logisphere.shared.domain.GeoPoint(latitude, longitude);
        Double distance = location == null || destination.latitude() == null || destination.longitude() == null ? null :
                org.saas.logisphere.shipment.dto.DeliveryDistance.meters(latitude.doubleValue(), longitude.doubleValue(),
                        destination.latitude().doubleValue(), destination.longitude().doubleValue());
        if ((distance == null || distance > 500) && (justification == null || justification.isBlank()))
            throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_LOCATION_JUSTIFICATION_REQUIRED", "Justification GPS obligatoire");
        var proof = org.saas.logisphere.shipment.infrastructure.entity.ProofOfDelivery.recordPrivateSignature(
                shipment.getId(), missionId, recipientName, signatureId, occurredAt, location, distance, justification);
        deliveryProofs.saveAndFlush(proof);
        shipment.changeStatus(ShipmentStatus.DELIVERED, occurredAt);
        shipment.changeLegStatus(legId, org.saas.logisphere.shipment.infrastructure.entity.LegStatus.COMPLETED, occurredAt);
        shipments.flush();
        return new org.saas.logisphere.shipment.dto.DeliveryFact(shipment.getId(), parcelId, legId,
                destination.addressId(), destination.phone(), shipment.getTrackingNumber());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.DeliveryFact failDirectDelivery(UUID tenantId, UUID agencyId, UUID legId,
            UUID parcelId, java.time.Instant occurredAt) {
        var s = requireDirectDelivery(tenantId, agencyId, legId, parcelId, ShipmentStatus.OUT_FOR_DELIVERY);
        requireDeliveryEligibility(s);
        s.changeStatus(ShipmentStatus.DELIVERY_FAILED, occurredAt);
        shipments.flush();
        return new org.saas.logisphere.shipment.dto.DeliveryFact(s.getId(), parcelId, legId, null, null, s.getTrackingNumber());
    }

    @Transactional(readOnly = true)
    public org.saas.logisphere.shipment.dto.DeliveryFailureInfo deliveryFailureInfo(UUID tenantId, UUID agencyId,
            UUID legId, UUID parcelId) {
        var id = shipments.findIdByTenantAndParcel(tenantId, parcelId).orElseThrow(() -> new NotFoundException("Colis introuvable"));
        var s = shipments.findByTenantIdAndId(tenantId, id)
                .filter(sh -> Objects.equals(sh.getAgencyId(), agencyId)
                        && sh.getLegs().stream().anyMatch(l -> l.getId().equals(legId)))
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        return new org.saas.logisphere.shipment.dto.DeliveryFailureInfo(s.getId(), s.getTrackingNumber(), s.getMaxDeliveryAttempts());
    }

    private void requireDeliveryEligibility(Shipment shipment) {
        if (!shipment.isPickupPlanningEligible() || shipment.isInternational()
                || shipment.getCodAmount() != null && shipment.getCodAmount().signum() != 0)
            throw new ConflictException("DELIVERY_NOT_ELIGIBLE", "Offre hors parcours direct sans OTP/COD");
    }

    private Shipment requireCollectedDirectDelivery(UUID tenantId, UUID agencyId, UUID legId, UUID parcelId) {
        return requireDirectDelivery(tenantId, agencyId, legId, parcelId, ShipmentStatus.PICKED_UP);
    }

    private Shipment requireDirectDelivery(UUID tenantId, UUID agencyId, UUID legId, UUID parcelId, ShipmentStatus required) {
        var id = shipments.findIdByTenantAndParcel(tenantId, parcelId)
                .orElseThrow(() -> new NotFoundException("Colis introuvable"));
        var shipment = shipments.lockByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new NotFoundException("Expedition introuvable"));
        if (!Objects.equals(agencyId, shipment.getAgencyId()) || shipment.getParcels().size() != 1
                || shipment.getLegs().size() != 1 || shipment.getStatus() != required
                || !shipment.getParcels().getFirst().getId().equals(parcelId)
                || shipment.getParcels().getFirst().getStatus() != required) {
            throw new ConflictException("DELIVERY_NOT_PLANNABLE", "Colis non collecte ou indisponible");
        }
        var leg = shipment.getLegs().getFirst();
        if (!leg.getId().equals(legId) || !tenantId.equals(leg.getOperatorTenantId())
                || leg.getTransportMode() != TransportMode.ROAD || leg.getFromHubId() != null || leg.getToHubId() != null
                || leg.getStatus() != org.saas.logisphere.shipment.infrastructure.entity.LegStatus.STARTED) {
            throw new ConflictException("DELIVERY_NOT_PLANNABLE", "Segment direct non disponible");
        }
        return shipment;
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.PickupContact pickupContact(UUID tenantId, UUID agencyId, UUID legId, UUID parcelId) {
        lockUncollectedPickup(tenantId, agencyId, legId, parcelId);
        var shipmentId = shipments.findIdByTenantAndParcel(tenantId, parcelId).orElseThrow();
        var shipment = shipments.lockByTenantIdAndId(tenantId, shipmentId).orElseThrow();
        var contact = bookings.pickupContact(tenantId, shipment.getBookingId(), shipment.getOriginAddressId());
        return new org.saas.logisphere.shipment.dto.PickupContact(contact.contactName(), contact.contactPhone(),
                contact.line1(), contact.line2(), contact.city(), contact.postalCode(), contact.countryCode());
    }

    /** Failure may be declared even if the expected parcel is not ready/present; the custody never changes. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.VerifiedPickup identifyUncollectedPickup(
            UUID tenantId, UUID agencyId, UUID legId, UUID parcelId) {
        lockUncollectedPickup(tenantId, agencyId, legId, parcelId);
        var shipmentId = shipments.findIdByTenantAndParcel(tenantId, parcelId).orElseThrow();
        return new org.saas.logisphere.shipment.dto.VerifiedPickup(shipmentId, parcelId, legId);
    }

    /** Validates identity AND readiness without changing transport or custody. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.VerifiedPickup verifyPickupScan(
            UUID tenantId, UUID agencyId, UUID legId, UUID parcelId, String barcode) {
        lockUncollectedPickup(tenantId, agencyId, legId, parcelId);
        var shipmentId = shipments.findIdByTenantAndParcel(tenantId, parcelId).orElseThrow();
        var shipment = shipments.lockByTenantIdAndId(tenantId, shipmentId).orElseThrow();
        var parcel = shipment.getParcels().getFirst();
        if (shipment.getStatus() != ShipmentStatus.READY_FOR_PICKUP || parcel.getStatus() != ShipmentStatus.READY_FOR_PICKUP) {
            throw new ConflictException("PICKUP_NOT_READY", "Colis non pret a collecter");
        }
        if (!parcel.getBarcode().equals(barcode)) {
            throw new org.saas.logisphere.shared.domain.DomainException("PICKUP_BARCODE_MISMATCH", "Le code ne correspond pas au colis attendu");
        }
        return new org.saas.logisphere.shipment.dto.VerifiedPickup(shipmentId, parcelId, legId);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.VerifiedPickup confirmPickup(UUID tenantId, UUID agencyId,
            UUID legId, UUID parcelId, String barcode, java.time.Instant occurredAt) {
        var verified = verifyPickupScan(tenantId, agencyId, legId, parcelId, barcode);
        var shipment = shipments.lockByTenantIdAndId(tenantId, verified.shipmentId()).orElseThrow();
        var leg = shipment.getLegs().getFirst();
        switch (leg.getStatus()) {
            case PLANNED -> {
                shipment.changeLegStatus(legId, org.saas.logisphere.shipment.infrastructure.entity.LegStatus.ASSIGNED, occurredAt);
                shipment.changeLegStatus(legId, org.saas.logisphere.shipment.infrastructure.entity.LegStatus.STARTED, occurredAt);
            }
            case ASSIGNED -> shipment.changeLegStatus(legId, org.saas.logisphere.shipment.infrastructure.entity.LegStatus.STARTED, occurredAt);
            case STARTED -> { }
            default -> throw new ConflictException("PICKUP_NOT_AVAILABLE", "Segment non demarrable");
        }
        shipment.changeStatus(ShipmentStatus.PICKED_UP, occurredAt);
        shipments.flush();
        return verified;
    }

    private static boolean awaitingPickup(ShipmentStatus status) {
        return status == ShipmentStatus.CREATED || status == ShipmentStatus.READY_FOR_PICKUP;
    }

    /** L'appelant document a contrôlé la réservation de l'organisation. Verrou conservé jusqu'au rendu. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public org.saas.logisphere.shipment.dto.ParcelLabel lockLabel(UUID tenantId, UUID bookingId, String tracking) {
        var shipment = shipments.lockForLabel(tenantId, bookingId, tracking)
                .orElseThrow(() -> new NotFoundException("Étiquette introuvable"));
        if (!shipment.isPickupPlanningEligible() || shipment.getParcels().size() != 1
                || shipment.getStatus() == ShipmentStatus.CANCELLED
                || shipment.getParcels().getFirst().getStatus() == ShipmentStatus.CANCELLED) {
            throw new ConflictException("LABEL_UNAVAILABLE", "Étiquette indisponible");
        }
        return new org.saas.logisphere.shipment.dto.ParcelLabel(shipment.getId(), shipment.getTrackingNumber(),
                shipment.getParcels().getFirst().getBarcode());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void labelAvailable(UUID tenantId, UUID shipmentId) {
        var shipment = shipments.lockByTenantIdAndId(tenantId, shipmentId)
                .orElseThrow(() -> new NotFoundException("Étiquette introuvable"));
        if (shipment.getStatus() == ShipmentStatus.CREATED) {
            shipment.markReadyForPickup();
        }
    }
}
