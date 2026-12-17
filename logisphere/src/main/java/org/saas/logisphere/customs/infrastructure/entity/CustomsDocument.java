package org.saas.logisphere.customs.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.IsoCodes;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Document douanier d'une expédition internationale. L'application aide à préparer les documents
 * mais ne garantit pas la conformité ni le dédouanement.
 */
@Entity
@Table(name = "customs_document", schema = "customs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomsDocument extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "shipment_id", nullable = false, updatable = false)
    private UUID shipmentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, length = 25)
    private CustomsDocumentType docType;

    @Column(name = "hs_code", length = 12)
    private String hsCode;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "quantity")
    private Integer quantity;

    @Column(name = "declared_value", precision = 14, scale = 2)
    private BigDecimal declaredValue;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "origin_country", length = 2)
    private String originCountry;

    @Enumerated(EnumType.STRING)
    @Column(name = "duties_payer", length = 10)
    private DutiesPayer dutiesPayer;

    @Enumerated(EnumType.STRING)
    @Column(name = "customs_status", nullable = false, length = 20)
    private CustomsStatus customsStatus;

    @Column(name = "file_url")
    private String fileUrl;

    private CustomsDocument(UUID tenantId, UUID shipmentId, CustomsDocumentType docType) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.shipmentId = Objects.requireNonNull(shipmentId, "shipmentId");
        this.docType = Objects.requireNonNull(docType, "docType");
        this.customsStatus = CustomsStatus.DRAFT;
    }

    public static CustomsDocument draft(UUID tenantId, UUID shipmentId, CustomsDocumentType docType) {
        return new CustomsDocument(tenantId, shipmentId, docType);
    }

    public void describeGoods(String hsCode, String description, Integer quantity, Money declaredValue,
                              String originCountry, DutiesPayer dutiesPayer) {
        if (customsStatus != CustomsStatus.DRAFT) {
            throw new DomainException("Seul un document en brouillon est modifiable");
        }
        if (quantity != null && quantity <= 0) {
            throw new DomainException("Quantité non positive");
        }
        this.hsCode = hsCode;
        this.description = description;
        this.quantity = quantity;
        this.declaredValue = declaredValue == null ? null : declaredValue.amount();
        this.currency = declaredValue == null ? null : declaredValue.currency();
        this.originCountry = originCountry == null ? null : IsoCodes.requireCountry(originCountry);
        this.dutiesPayer = dutiesPayer;
    }

    public void attachFile(String fileUrl) {
        this.fileUrl = fileUrl;
    }

    public void changeStatus(CustomsStatus target) {
        customsStatus = LifecycleStatus.transition(customsStatus, target);
    }
}
