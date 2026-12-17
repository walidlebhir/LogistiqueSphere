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
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.LifecycleStatus;
import org.saas.logisphere.shared.domain.Money;

import java.math.BigDecimal;
import java.util.Objects;

/** Colis d'une expédition, identifié par un code-barres unique. Créé uniquement via {@link Shipment#addParcel}. */
@Entity
@Table(name = "parcel", schema = "shipment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Parcel extends AuditableEntity {

    @Column(name = "barcode", nullable = false, unique = true, length = 40, updatable = false)
    private String barcode;

    @Column(name = "weight_kg", nullable = false, precision = 10, scale = 3)
    private BigDecimal weightKg;

    @Column(name = "length_cm", precision = 8, scale = 2)
    private BigDecimal lengthCm;

    @Column(name = "width_cm", precision = 8, scale = 2)
    private BigDecimal widthCm;

    @Column(name = "height_cm", precision = 8, scale = 2)
    private BigDecimal heightCm;

    @Column(name = "content_description", length = 255)
    private String contentDescription;

    @Column(name = "declared_value", precision = 14, scale = 2)
    private BigDecimal declaredValue;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "fragile", nullable = false)
    private boolean fragile;

    @Column(name = "regulated", nullable = false)
    private boolean regulated;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ShipmentStatus status;

    Parcel(String barcode, BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm,
           String contentDescription, Money declaredValue, boolean fragile, boolean regulated, ShipmentStatus status) {
        super(Ids.newId());
        this.barcode = Objects.requireNonNull(barcode, "barcode");
        this.weightKg = Objects.requireNonNull(weightKg, "weightKg");
        if (weightKg.signum() <= 0) {
            throw new DomainException("Poids de colis non positif");
        }
        this.lengthCm = lengthCm;
        this.widthCm = widthCm;
        this.heightCm = heightCm;
        this.contentDescription = contentDescription;
        this.declaredValue = declaredValue == null ? null : declaredValue.amount();
        this.currency = declaredValue == null ? null : declaredValue.currency();
        this.fragile = fragile;
        this.regulated = regulated;
        this.status = Objects.requireNonNull(status, "status");
    }

    void changeStatus(ShipmentStatus target) {
        status = LifecycleStatus.transition(status, target);
    }

    public Money getDeclaredMoney() {
        return declaredValue == null ? null : new Money(declaredValue, currency);
    }
}
