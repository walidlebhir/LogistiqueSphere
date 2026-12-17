package org.saas.logisphere.shipment.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.TransportMode;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Segment de transport. Chaque segment a un opérateur (le transporteur ou un partenaire) ;
 * un partenaire n'accède qu'à ses propres segments. Créé uniquement via {@link Shipment#planLeg}.
 */
@Entity
@Table(name = "transport_leg", schema = "shipment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransportLeg extends AuditableEntity {

    @Column(name = "sequence", nullable = false)
    private int sequence;

    @Column(name = "operator_tenant_id", nullable = false)
    private UUID operatorTenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transport_mode", nullable = false, length = 10)
    private TransportMode transportMode;

    @Column(name = "from_hub_id")
    private UUID fromHubId;

    @Column(name = "to_hub_id")
    private UUID toHubId;

    @Column(name = "from_address_id")
    private UUID fromAddressId;

    @Column(name = "to_address_id")
    private UUID toAddressId;

    @Column(name = "planned_departure")
    private Instant plannedDeparture;

    @Column(name = "planned_arrival")
    private Instant plannedArrival;

    @Column(name = "actual_departure")
    private Instant actualDeparture;

    @Column(name = "actual_arrival")
    private Instant actualArrival;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private LegStatus status;

    @Column(name = "handover_proof_url")
    private String handoverProofUrl;

    TransportLeg(int sequence, UUID operatorTenantId, TransportMode transportMode, UUID fromHubId, UUID toHubId,
                 UUID fromAddressId, UUID toAddressId, Instant plannedDeparture, Instant plannedArrival) {
        super(Ids.newId());
        this.sequence = sequence;
        this.operatorTenantId = Objects.requireNonNull(operatorTenantId, "operatorTenantId");
        this.transportMode = Objects.requireNonNull(transportMode, "transportMode");
        this.fromHubId = fromHubId;
        this.toHubId = toHubId;
        this.fromAddressId = fromAddressId;
        this.toAddressId = toAddressId;
        this.plannedDeparture = plannedDeparture;
        this.plannedArrival = plannedArrival;
        this.status = LegStatus.PLANNED;
    }

    void changeStatus(LegStatus target, Instant at) {
        status = LifecycleStatus.transition(status, target);
        if (target == LegStatus.STARTED && actualDeparture == null) {
            actualDeparture = at;
        }
        if (target == LegStatus.COMPLETED || target == LegStatus.HANDED_OVER) {
            actualArrival = at;
        }
    }

    void recordHandoverProof(String proofUrl) {
        this.handoverProofUrl = Objects.requireNonNull(proofUrl, "proofUrl");
    }
}
