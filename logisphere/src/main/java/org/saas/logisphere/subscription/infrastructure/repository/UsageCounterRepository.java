package org.saas.logisphere.subscription.infrastructure.repository;

import org.saas.logisphere.subscription.infrastructure.entity.UsageCounter;
import org.saas.logisphere.subscription.infrastructure.entity.UsageMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Compteurs de quotas. Les mises à jour sont des UPDATE conditionnels atomiques.
 * <p>
 * Pas de {@code clearAutomatically} : ces méthodes sont appelées dans la transaction d'un autre module
 * (ex. création de véhicule) et vider le contexte de persistance détacherait ses entités en cours.
 * {@code @Transactional} : rejoint la transaction de l'appelant, ou en ouvre une si l'appel est isolé.
 */
public interface UsageCounterRepository extends JpaRepository<UsageCounter, UUID> {

    Optional<UsageCounter> findByTenantIdAndMetricAndPeriodStart(UUID tenantId, UsageMetric metric, LocalDate periodStart);

    List<UsageCounter> findAllByTenantIdAndPeriodEndGreaterThanEqualOrderByMetric(UUID tenantId, LocalDate day);

    /**
     * Consommation atomique : renvoie 1 si le quota le permet, 0 sinon. Deux requêtes
     * concurrentes ne peuvent pas dépasser la limite.
     */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("""
            update UsageCounter c set c.usedValue = c.usedValue + :amount
            where c.id = :id and (c.limitValue is null or c.usedValue + :amount <= c.limitValue)
            """)
    int tryConsume(@Param("id") UUID id, @Param("amount") long amount);

    /** Libération atomique (ex. véhicule archivé) ; ne descend jamais sous zéro. */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("""
            update UsageCounter c set c.usedValue = c.usedValue - :amount
            where c.id = :id and c.usedValue >= :amount
            """)
    int tryRelease(@Param("id") UUID id, @Param("amount") long amount);
}
