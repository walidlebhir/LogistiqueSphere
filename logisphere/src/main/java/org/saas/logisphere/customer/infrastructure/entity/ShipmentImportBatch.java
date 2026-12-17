package org.saas.logisphere.customer.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;

import java.util.Objects;
import java.util.UUID;

/**
 * Lot d'import d'expéditions d'une organisation B2B (US-B2B-04). Le lot est validé ligne par ligne avant création
 * (CA2) : il conserve les compteurs et la liste des erreurs (ligne, colonne, motif) au format JSON pour produire
 * le rapport téléchargeable. Un lot n'est plus modifié après sa création.
 */
@Entity
@Table(name = "shipment_import_batch", schema = "customer")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShipmentImportBatch extends AuditableEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "created_by_customer_id", updatable = false)
    private UUID createdByCustomerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10, updatable = false)
    private ImportSource source;

    @Column(name = "file_name", length = 255, updatable = false)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(name = "carrier_strategy", nullable = false, length = 20, updatable = false)
    private CarrierStrategy carrierStrategy;

    @Column(name = "carrier_tenant_id", updatable = false)
    private UUID carrierTenantId;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "created_rows", nullable = false)
    private int createdRows;

    @Column(name = "duplicate_rows", nullable = false)
    private int duplicateRows;

    @Column(name = "error_rows", nullable = false)
    private int errorRows;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ImportBatchStatus status;

    /** Erreurs de validation, liste JSON de {line, column, reason}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "errors", nullable = false, columnDefinition = "jsonb")
    private String errors;

    private ShipmentImportBatch(UUID organizationId, UUID createdByCustomerId, ImportSource source, String fileName,
                                CarrierStrategy carrierStrategy, UUID carrierTenantId) {
        super(Ids.newId());
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.createdByCustomerId = createdByCustomerId;
        this.source = Objects.requireNonNull(source, "source");
        this.fileName = fileName;
        this.carrierStrategy = Objects.requireNonNull(carrierStrategy, "carrierStrategy");
        if ((carrierStrategy == CarrierStrategy.FIXED_CARRIER) != (carrierTenantId != null)) {
            throw new DomainException("CARRIER_SELECTION_INVALID",
                    "Indiquez un transporteur pour un lot à transporteur imposé, et seulement dans ce cas");
        }
        this.carrierTenantId = carrierTenantId;
        this.status = ImportBatchStatus.REJECTED;
        this.errors = "[]";
    }

    /** Ouvre un lot ; les compteurs sont fixés par {@link #complete} une fois toutes les lignes validées. */
    public static ShipmentImportBatch open(UUID organizationId, UUID createdByCustomerId, ImportSource source,
                                           String fileName, CarrierStrategy strategy, UUID carrierTenantId) {
        return new ShipmentImportBatch(organizationId, createdByCustomerId, source, fileName, strategy, carrierTenantId);
    }

    /**
     * Enregistre le résultat de la validation. Statut : REJECTED si aucune ligne n'est valide (ni créée ni déjà
     * importée), PARTIALLY_VALIDATED s'il reste des erreurs, sinon VALIDATED.
     */
    public void complete(int totalRows, int createdRows, int duplicateRows, int errorRows, String errorsJson) {
        if (totalRows < 0 || createdRows < 0 || duplicateRows < 0 || errorRows < 0
                || createdRows + duplicateRows + errorRows != totalRows) {
            throw new DomainException("Compteurs d'import incohérents");
        }
        this.totalRows = totalRows;
        this.createdRows = createdRows;
        this.duplicateRows = duplicateRows;
        this.errorRows = errorRows;
        this.errors = errorsJson == null ? "[]" : errorsJson;
        this.status = createdRows + duplicateRows == 0 ? ImportBatchStatus.REJECTED
                : errorRows > 0 ? ImportBatchStatus.PARTIALLY_VALIDATED : ImportBatchStatus.VALIDATED;
    }
}
