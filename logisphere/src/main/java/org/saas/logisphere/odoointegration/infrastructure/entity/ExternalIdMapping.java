package org.saas.logisphere.odoointegration.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** Correspondance entre un objet local et son enregistrement Odoo (modèle + identifiant). */
@Entity
@Table(name = "external_id_mapping", schema = "odoointegration",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_mapping_local", columnNames = {"local_type", "local_id"}),
                @UniqueConstraint(name = "uq_mapping_odoo", columnNames = {"odoo_model", "odoo_id"})})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExternalIdMapping extends AuditableEntity {

    @Column(name = "local_type", nullable = false, length = 50, updatable = false)
    private String localType;

    @Column(name = "local_id", nullable = false, updatable = false)
    private UUID localId;

    @Column(name = "odoo_model", nullable = false, length = 80, updatable = false)
    private String odooModel;

    @Column(name = "odoo_id", nullable = false, length = 50, updatable = false)
    private String odooId;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    private ExternalIdMapping(String localType, UUID localId, String odooModel, String odooId) {
        super(Ids.newId());
        this.localType = Objects.requireNonNull(localType, "localType");
        this.localId = Objects.requireNonNull(localId, "localId");
        this.odooModel = Objects.requireNonNull(odooModel, "odooModel");
        this.odooId = Objects.requireNonNull(odooId, "odooId");
    }

    public static ExternalIdMapping map(String localType, UUID localId, String odooModel, String odooId) {
        return new ExternalIdMapping(localType, localId, odooModel, odooId);
    }

    public void markSynced(Instant at) {
        this.lastSyncedAt = at;
    }
}
