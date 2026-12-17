package org.saas.logisphere.shipment.infrastructure.repository;

import org.saas.logisphere.shipment.dto.IncidentStatus;
import org.saas.logisphere.shipment.dto.IncidentType;
import org.saas.logisphere.shipment.infrastructure.entity.Incident;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Incidents : toujours lus dans le périmètre d'un tenant (donnée privée, RG-TR-11). */
public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    List<Incident> findAllByTenantIdAndStatus(UUID tenantId, IncidentStatus status);

    Optional<Incident> findByTenantIdAndId(UUID tenantId, UUID id);

    long countByTenantIdAndStatusIn(UUID tenantId, List<IncidentStatus> statuses);

    /** Liste filtrable ; {@code reportedBy} non nul limite aux incidents déclarés par cet employé (chauffeur). */
    @Query("""
            select i from Incident i
            where i.tenantId = :tenantId
              and (:status is null or i.status = :status)
              and (:type is null or i.type = :type)
              and (:vehicleId is null or i.vehicleId = :vehicleId)
              and (:missionId is null or i.missionId = :missionId)
              and (:reportedBy is null or i.reportedBy = :reportedBy)
            """)
    Page<Incident> search(@Param("tenantId") UUID tenantId, @Param("status") IncidentStatus status,
                          @Param("type") IncidentType type, @Param("vehicleId") UUID vehicleId,
                          @Param("missionId") UUID missionId, @Param("reportedBy") UUID reportedBy,
                          Pageable pageable);
}
