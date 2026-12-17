package org.saas.logisphere.subscription.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.UniqueConstraint;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Consommation d'un quota sur une période. La consommation concurrente passe par
 * l'UPDATE conditionnel atomique du dépôt ({@code tryConsume}) ; une limite nulle signifie illimité.
 */
@Entity
@Table(name = "usage_counter", schema = "subscription",
        uniqueConstraints = @UniqueConstraint(name = "uq_usage_counter_period",
                columnNames = {"tenant_id", "metric", "period_start"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UsageCounter extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "metric", nullable = false, length = 20, updatable = false)
    private UsageMetric metric;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false, updatable = false)
    private LocalDate periodEnd;

    @Column(name = "used_value", nullable = false)
    private long usedValue;

    @Column(name = "limit_value")
    private Long limitValue;

    private UsageCounter(UUID tenantId, UsageMetric metric, LocalDate periodStart, LocalDate periodEnd, Long limitValue) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.metric = Objects.requireNonNull(metric, "metric");
        this.periodStart = Objects.requireNonNull(periodStart, "periodStart");
        this.periodEnd = Objects.requireNonNull(periodEnd, "periodEnd");
        if (periodEnd.isBefore(periodStart)) {
            throw new DomainException("Période de quota invalide");
        }
        this.limitValue = limitValue;
    }

    public static UsageCounter open(UUID tenantId, UsageMetric metric, LocalDate periodStart, LocalDate periodEnd,
                                    Long limitValue) {
        return new UsageCounter(tenantId, metric, periodStart, periodEnd, limitValue);
    }

    public void consume(long amount) {
        if (amount <= 0) {
            throw new DomainException("Consommation non positive : " + amount);
        }
        if (limitValue != null && usedValue + amount > limitValue) {
            throw new QuotaExceededException(metric.name(), limitValue);
        }
        usedValue += amount;
    }

    public void changeLimit(Long limitValue) {
        this.limitValue = limitValue;
    }
}
