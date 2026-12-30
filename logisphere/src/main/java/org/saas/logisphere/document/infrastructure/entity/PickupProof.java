package org.saas.logisphere.document.infrastructure.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.document.dto.PickupProofKind;
import org.saas.logisphere.shared.domain.BaseEntity;
import java.util.UUID;

/** Bounded private bytes paired with DocumentMetadata, immutable and scoped to one assignment. */
@Entity
@Table(schema = "document", name = "pickup_proof")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PickupProof extends BaseEntity {
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;
    @Column(name = "mission_id", nullable = false, updatable = false)
    private UUID missionId;
    @Column(name = "assignment_id", nullable = false, updatable = false)
    private UUID assignmentId;
    @Column(name = "actor_employee_id", nullable = false, updatable = false)
    private UUID actorEmployeeId;
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 24, updatable = false)
    private PickupProofKind kind;
    @Column(name = "content", nullable = false, columnDefinition = "bytea", updatable = false)
    private byte[] content;

    public PickupProof(UUID metadataId, UUID tenantId, UUID missionId, UUID assignmentId,
            UUID actorEmployeeId, PickupProofKind kind, byte[] content) {
        super(metadataId);
        this.tenantId = tenantId;
        this.missionId = missionId;
        this.assignmentId = assignmentId;
        this.actorEmployeeId = actorEmployeeId;
        this.kind = kind;
        this.content = content.clone();
    }
}
