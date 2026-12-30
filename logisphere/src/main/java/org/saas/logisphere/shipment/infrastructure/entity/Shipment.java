package org.saas.logisphere.shipment.infrastructure.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.TransportMode;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Expédition : colis et segments ordonnés, enregistrés avec elle (cascade). Le tenant propriétaire voit tout ;
 * un opérateur partenaire ne voit que ses segments. Le lien de suivi invité utilise un jeton non devinable.
 */
@Entity
@Table(name = "shipment", schema = "shipment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shipment extends BaseEntity {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Column(name = "booking_id", nullable = false, updatable = false)
    private UUID bookingId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "tracking_number", nullable = false, unique = true, length = 30, updatable = false)
    private String trackingNumber;

    @Column(name = "guest_tracking_token", nullable = false, unique = true, length = 64, updatable = false)
    private String guestTrackingToken;

    @Column(name = "origin_address_id")
    private UUID originAddressId;

    @Column(name = "destination_address_id")
    private UUID destinationAddressId;

    @Column(name = "international", nullable = false)
    private boolean international;

    @Column(name = "cod_amount", precision = 14, scale = 2)
    private BigDecimal codAmount;

    @Column(name = "cod_currency", length = 3)
    private String codCurrency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ShipmentStatus status;

    @Column(name = "return_of_shipment_id", updatable = false)
    private UUID returnOfShipmentId;

    @Column(name = "pickup_planning_eligible", nullable = false, updatable = false)
    private boolean pickupPlanningEligible;

    @Column(name = "max_delivery_attempts", nullable = false, updatable = false)
    private int maxDeliveryAttempts = 3;

    public void recordDeliveryAttemptLimit(Integer limit) {
        if (limit != null) {
            if (limit < 1) throw new DomainException("DELIVERY_ATTEMPT_LIMIT_INVALID", "Limite positive requise");
            maxDeliveryAttempts = limit;
        }
    }

    @Column(name = "agency_id")
    private UUID agencyId;

    @Column(name = "offer_id", updatable = false)
    private UUID offerId;

    @Column(name = "offer_name", length = 150, updatable = false)
    private String offerName;

    @Column(name = "pickup_service_type", length = 20, updatable = false)
    private String pickupServiceType;

    @Column(name = "origin_city", length = 100, updatable = false)
    private String originCity;

    @Column(name = "destination_city", length = 100, updatable = false)
    private String destinationCity;

    @Column(name = "pickup_slot_start", updatable = false)
    private Instant pickupSlotStart;

    @Column(name = "pickup_slot_end", updatable = false)
    private Instant pickupSlotEnd;

    @Column(name = "estimated_delivery_at")
    private Instant estimatedDeliveryAt;

    @Column(name = "tracking_final_at")
    private Instant trackingFinalAt;

    @Column(name = "guest_tracking_revoked_at")
    private Instant guestTrackingRevokedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "shipment_id", nullable = false, updatable = false)
    private List<Parcel> parcels = new ArrayList<>();

    @Getter(AccessLevel.NONE)
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "shipment_id", nullable = false, updatable = false)
    @OrderBy("sequence")
    private List<TransportLeg> legs = new ArrayList<>();

    private Shipment(UUID bookingId, UUID tenantId, UUID origin, UUID destination, boolean international,
                     Money cod, UUID returnOf, Instant now) {
        this(bookingId, tenantId, origin, destination, international, cod, returnOf, now, generateTrackingNumber());
    }

    private Shipment(UUID bookingId, UUID tenantId, UUID origin, UUID destination, boolean international,
                     Money cod, UUID returnOf, Instant now, String trackingNumber) {
        super(Ids.newId());
        if (cod != null && cod.isNegative()) {
            throw new DomainException("Montant COD négatif");
        }
        this.bookingId = Objects.requireNonNull(bookingId, "bookingId");
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        if (trackingNumber == null || trackingNumber.isBlank() || trackingNumber.length() > 30) {
            throw new DomainException("Numéro de suivi invalide");
        }
        this.trackingNumber = trackingNumber;
        this.guestTrackingToken = generateGuestToken();
        this.originAddressId = origin;
        this.destinationAddressId = destination;
        this.international = international;
        this.codAmount = cod == null ? null : cod.amount();
        this.codCurrency = cod == null ? null : cod.currency();
        this.returnOfShipmentId = returnOf;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.status = ShipmentStatus.CREATED;
    }

    public static Shipment create(UUID bookingId, UUID tenantId, UUID originAddressId, UUID destinationAddressId,
                                  boolean international, Money codAmount, Instant now) {
        return new Shipment(bookingId, tenantId, originAddressId, destinationAddressId, international, codAmount,
                null, now);
    }

    /**
     * Expédition d'une réservation confirmée, au numéro de suivi déjà attribué par la réservation (le client le voit
     * dès la confirmation, avec l'expédition créée dans la même transaction).
     */
    public static Shipment createForBooking(UUID bookingId, UUID tenantId, String trackingNumber, UUID originAddressId,
                                            UUID destinationAddressId, boolean international, Money codAmount,
                                            Instant now) {
        return new Shipment(bookingId, tenantId, originAddressId, destinationAddressId, international, codAmount,
                null, now, trackingNumber);
    }

    /** Snapshot de collecte au moment de la confirmation, avant la première persistance. */
    public void recordPickupPlanning(UUID offerId, String offerName, String serviceType, String originCity, String destinationCity,
                                     Instant slotStart, Instant slotEnd, boolean eligible) {
        if (version != null || this.offerId != null) {
            throw new DomainException("Les données de planification sont figées à la création");
        }
        this.offerId = offerId;
        this.offerName = offerName;
        this.pickupServiceType = "STANDARD".equals(serviceType) || "EXPRESS".equals(serviceType) ? serviceType : null;
        this.originCity = originCity;
        this.destinationCity = destinationCity;
        this.pickupSlotStart = slotStart;
        this.pickupSlotEnd = slotEnd;
        this.pickupPlanningEligible = eligible;
    }

    /** Expédition inverse (retour expéditeur) liée à l'expédition d'origine. */
    public Shipment createReturn(Instant now) {
        if (status != ShipmentStatus.DELIVERY_FAILED && status != ShipmentStatus.RETURNING
                && status != ShipmentStatus.DELIVERED) {
            throw new DomainException("Retour impossible depuis l'état " + status);
        }
        return new Shipment(bookingId, tenantId, destinationAddressId, originAddressId, international, null,
                getId(), now);
    }

    public Parcel addParcel(BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm,
                            String contentDescription, Money declaredValue, boolean fragile, boolean regulated) {
        requireStatus(ShipmentStatus.CREATED, ShipmentStatus.READY_FOR_PICKUP);
        Parcel parcel = new Parcel(trackingNumber + "-" + (parcels.size() + 1), weightKg, lengthCm, widthCm,
                heightCm, contentDescription, declaredValue, fragile, regulated, status);
        parcels.add(parcel);
        return parcel;
    }

    public TransportLeg planLeg(UUID operatorTenantId, TransportMode mode, UUID fromHubId, UUID toHubId,
                                UUID fromAddressId, UUID toAddressId, Instant plannedDeparture, Instant plannedArrival) {
        if (status.isFinal()) {
            throw new DomainException("Expédition terminée : aucun segment ne peut être ajouté");
        }
        if (plannedDeparture != null && plannedArrival != null && plannedArrival.isBefore(plannedDeparture)) {
            throw new DomainException("Arrivée prévue avant le départ");
        }
        TransportLeg leg = new TransportLeg(legs.size() + 1, operatorTenantId, mode, fromHubId, toHubId,
                fromAddressId, toAddressId, plannedDeparture, plannedArrival);
        legs.add(leg);
        return leg;
    }

    public void markReadyForPickup() {
        if (parcels.isEmpty()) {
            throw new DomainException("Une expédition sans colis ne peut pas être collectée");
        }
        changeStatus(ShipmentStatus.READY_FOR_PICKUP, null);
    }

    /** Rattachement initial uniquement, avant la collecte. */
    public void assignPickupAgency(UUID agencyId) {
        if (this.agencyId != null || !pickupPlanningEligible || !awaitingPickup(status)
                || parcels.size() != 1 || !awaitingPickup(parcels.getFirst().getStatus())) {
            throw new ConflictException("PICKUP_NOT_ASSIGNABLE", "L'expédition n'est plus disponible pour un rattachement initial");
        }
        this.agencyId = Objects.requireNonNull(agencyId, "agencyId");
    }

    private static boolean awaitingPickup(ShipmentStatus status) {
        return status == ShipmentStatus.CREATED || status == ShipmentStatus.READY_FOR_PICKUP;
    }

    /** Change l'état de l'expédition et de ses colis encore actifs. */
    public void changeStatus(ShipmentStatus target, Instant at) {
        ShipmentStatus next = LifecycleStatus.transition(status, target);
        if (next.isFinal() && !status.isFinal()) {
            trackingFinalAt = Objects.requireNonNull(at, "finalAt");
            if (next == ShipmentStatus.DELIVERED) deliveredAt = trackingFinalAt;
        }
        status = next;
        for (Parcel parcel : parcels) {
            if (!parcel.getStatus().isFinal() && parcel.getStatus().canTransitionTo(target)) {
                parcel.changeStatus(target);
            }
        }
    }

    public Instant guestTrackingExpiresAt() {
        return trackingFinalAt == null ? null : trackingFinalAt.plus(30, java.time.temporal.ChronoUnit.DAYS);
    }

    public boolean guestTrackingActiveAt(Instant now) {
        return guestTrackingRevokedAt == null && (!status.isFinal()
                || (trackingFinalAt != null && now.isBefore(guestTrackingExpiresAt())));
    }

    public void revokeGuestTracking(Instant now) {
        if (guestTrackingRevokedAt == null) guestTrackingRevokedAt = Objects.requireNonNull(now);
    }

    public void changeParcelStatus(UUID parcelId, ShipmentStatus target) {
        parcels.stream().filter(p -> p.getId().equals(parcelId)).findFirst()
                .orElseThrow(() -> new DomainException("Colis inconnu dans l'expédition : " + parcelId))
                .changeStatus(target);
    }

    public void changeLegStatus(UUID legId, LegStatus target, Instant at) {
        leg(legId).changeStatus(target, at);
    }

    public void recordHandoverProof(UUID legId, String proofUrl) {
        leg(legId).recordHandoverProof(proofUrl);
    }

    public void reviseEstimatedDelivery(Instant estimatedDeliveryAt) {
        this.estimatedDeliveryAt = estimatedDeliveryAt;
    }

    /** Accès du tenant : propriétaire, ou opérateur d'au moins un segment. */
    public boolean isVisibleToTenant(UUID tenantId) {
        return this.tenantId.equals(tenantId) || legs.stream().anyMatch(l -> l.getOperatorTenantId().equals(tenantId));
    }

    /** Segments visibles par un tenant : tous pour le propriétaire, uniquement les siens pour un partenaire. */
    public List<TransportLeg> legsVisibleTo(UUID tenantId) {
        if (this.tenantId.equals(tenantId)) {
            return getLegs();
        }
        return legs.stream().filter(l -> l.getOperatorTenantId().equals(tenantId)).toList();
    }

    public Money getCod() {
        return codAmount == null ? null : new Money(codAmount, codCurrency);
    }

    public List<Parcel> getParcels() {
        return Collections.unmodifiableList(parcels);
    }

    public List<TransportLeg> getLegs() {
        return Collections.unmodifiableList(legs);
    }

    private TransportLeg leg(UUID legId) {
        return legs.stream().filter(l -> l.getId().equals(legId)).findFirst()
                .orElseThrow(() -> new DomainException("Segment inconnu dans l'expédition : " + legId));
    }

    private void requireStatus(ShipmentStatus... allowed) {
        for (ShipmentStatus candidate : allowed) {
            if (status == candidate) {
                return;
            }
        }
        throw new DomainException("Opération impossible dans l'état " + status);
    }

    private static String generateTrackingNumber() {
        StringBuilder builder = new StringBuilder("LS");
        for (int i = 0; i < 12; i++) {
            builder.append(RANDOM.nextInt(10));
        }
        return builder.toString();
    }

    private static String generateGuestToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
