package org.saas.logisphere.odoointegration.infrastructure.repository;

import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxEvent;
import org.saas.logisphere.odoointegration.infrastructure.entity.OutboxStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    List<OutboxEvent> findTop100ByStatusInAndNextAttemptAtBeforeOrderByCreatedAtAsc(
            Collection<OutboxStatus> statuses, Instant now);

    /**
     * Réserve les événements dus (verrou {@code FOR UPDATE SKIP LOCKED} : plusieurs instances se partagent la file
     * sans verrou distribué). Ordre garanti par agrégat : un événement n'est pas pris tant qu'un événement plus
     * ancien du même agrégat attend encore (PENDING/FAILED, y compris réservé par une autre instance).
     * Un événement DEAD ne bloque pas les suivants (sinon l'agrégat serait figé jusqu'à l'intervention).
     * À appeler dans une transaction courte, qui pose ensuite un bail ({@code lease}) sur chaque ligne.
     */
    @Query(value = """
            SELECT e.* FROM odoointegration.outbox_event e
            WHERE e.status IN ('PENDING', 'FAILED')
              AND e.next_attempt_at <= :now
              AND NOT EXISTS (
                  SELECT 1 FROM odoointegration.outbox_event o
                  WHERE o.aggregate_id = e.aggregate_id
                    AND o.status IN ('PENDING', 'FAILED')
                    AND (o.created_at < e.created_at OR (o.created_at = e.created_at AND o.id < e.id)))
            ORDER BY e.created_at, e.id
            LIMIT :limit
            FOR UPDATE OF e SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> lockDue(@Param("now") Instant now, @Param("limit") int limit);

    List<OutboxEvent> findByStatusOrderByCreatedAtDesc(OutboxStatus status, Pageable page);

    List<OutboxEvent> findAllByOrderByCreatedAtDesc(Pageable page);

    long countByStatus(OutboxStatus status);
}
