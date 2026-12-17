package org.saas.logisphere.analytics.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.Ids;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Indicateurs quotidiens d'un transporteur (modèle de lecture, recalculable à partir des événements).
 * Jamais utilisé comme source de vérité financière ou opérationnelle.
 */
@Entity
@Table(name = "daily_carrier_metric", schema = "analytics",
        uniqueConstraints = @UniqueConstraint(name = "uq_daily_carrier_metric",
                columnNames = {"tenant_id", "metric_date", "currency"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyCarrierMetric extends BaseEntity {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "metric_date", nullable = false, updatable = false)
    private LocalDate metricDate;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "bookings_confirmed", nullable = false)
    private long bookingsConfirmed;

    @Column(name = "shipments_delivered", nullable = false)
    private long shipmentsDelivered;

    @Column(name = "deliveries_failed", nullable = false)
    private long deliveriesFailed;

    @Column(name = "gross_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal grossAmount;

    @Column(name = "commission_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal commissionAmount;

    @Column(name = "computed_at", nullable = false)
    private Instant computedAt;

    private DailyCarrierMetric(UUID tenantId, LocalDate metricDate, String currency, Instant computedAt) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.metricDate = Objects.requireNonNull(metricDate, "metricDate");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.grossAmount = BigDecimal.ZERO.setScale(2);
        this.commissionAmount = BigDecimal.ZERO.setScale(2);
        this.computedAt = Objects.requireNonNull(computedAt, "computedAt");
    }

    public static DailyCarrierMetric start(UUID tenantId, LocalDate metricDate, String currency, Instant now) {
        return new DailyCarrierMetric(tenantId, metricDate, currency, now);
    }

    /** Remplace les valeurs par un recalcul complet (idempotent). */
    public void recompute(long bookingsConfirmed, long shipmentsDelivered, long deliveriesFailed,
                          BigDecimal grossAmount, BigDecimal commissionAmount, Instant at) {
        this.bookingsConfirmed = bookingsConfirmed;
        this.shipmentsDelivered = shipmentsDelivered;
        this.deliveriesFailed = deliveriesFailed;
        this.grossAmount = grossAmount;
        this.commissionAmount = commissionAmount;
        this.computedAt = at;
    }
}
