package org.saas.logisphere.customer.infrastructure.repository;

import org.saas.logisphere.customer.infrastructure.entity.Address;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AddressRepository extends JpaRepository<Address, UUID> {

    Optional<Address> findByCustomerIdAndId(UUID customerId, UUID id);

    List<Address> findAllByCustomerId(UUID customerId);

    List<Address> findAllByOrganizationId(UUID organizationId);

    // ---------------------------------------------------------------- Carnet de destinataires B2B (US-B2B-03)
    // Toujours filtré par organisation : un identifiant d'une autre organisation donne « introuvable » (404).

    Optional<Address> findByOrganizationIdAndId(UUID organizationId, UUID id);

    /** Destinataires actifs du carnet, recherche optionnelle sur nom, téléphone ou ville. */
    @Query("""
            select a from Address a
            where a.organizationId = :organizationId and a.dedupKey is not null and a.archivedAt is null
              and (:search = '' or lower(a.contactName) like concat('%', :search, '%')
                   or a.contactPhone like concat('%', :search, '%')
                   or lower(a.city) like concat('%', :search, '%'))
            order by a.contactName asc
            """)
    Page<Address> searchRecipients(@Param("organizationId") UUID organizationId, @Param("search") String search,
                                   Pageable pageable);

    /** Clés de déduplication déjà présentes parmi celles proposées (import en lot sans N requêtes). */
    @Query("""
            select a.dedupKey from Address a
            where a.organizationId = :organizationId and a.archivedAt is null and a.dedupKey in :keys
            """)
    List<String> findExistingDedupKeys(@Param("organizationId") UUID organizationId,
                                       @Param("keys") Collection<String> keys);

    boolean existsByOrganizationIdAndDedupKeyAndArchivedAtIsNull(UUID organizationId, String dedupKey);
}
