package org.saas.logisphere.document.infrastructure.repository;

import org.saas.logisphere.document.infrastructure.entity.PickupProof;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface PickupProofRepository extends JpaRepository<PickupProof, UUID> {
    Optional<PickupProof> findByIdAndTenantIdAndMissionIdAndAssignmentIdAndActorEmployeeId(
            UUID id, UUID tenantId, UUID missionId, UUID assignmentId, UUID actorEmployeeId);
    Optional<PickupProof> findByIdAndTenantIdAndMissionId(UUID id, UUID tenantId, UUID missionId);
    @org.springframework.data.jpa.repository.Query("""
            select p.kind from PickupProof p where p.id = :id and p.tenantId = :tenantId and p.missionId = :missionId
            """)
    Optional<org.saas.logisphere.document.dto.PickupProofKind> findKind(
            @org.springframework.data.repository.query.Param("id") UUID id,
            @org.springframework.data.repository.query.Param("tenantId") UUID tenantId,
            @org.springframework.data.repository.query.Param("missionId") UUID missionId);
    long countByTenantIdAndMissionIdAndAssignmentId(UUID tenantId, UUID missionId, UUID assignmentId);
}
