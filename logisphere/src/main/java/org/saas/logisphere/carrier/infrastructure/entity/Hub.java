package org.saas.logisphere.carrier.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** Hub logistique du transporteur (tri, transit, stockage temporaire). Code unique par tenant. */
@Entity
@Table(name = "hub", schema = "carrier",
        uniqueConstraints = @UniqueConstraint(name = "uq_hub_tenant_code", columnNames = {"tenant_id", "code"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Hub extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "code", nullable = false, length = 30)
    private String code;

    @Embedded
    private PostalAddress address;

    @Column(name = "capacity_m3", precision = 10, scale = 2)
    private BigDecimal capacityM3;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SiteStatus status;

    private Hub(UUID tenantId, String name, String code, PostalAddress address, BigDecimal capacityM3) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.name = Objects.requireNonNull(name, "name");
        this.code = Objects.requireNonNull(code, "code");
        this.address = Objects.requireNonNull(address, "address");
        this.capacityM3 = capacityM3;
        this.status = SiteStatus.ACTIVE;
    }

    public static Hub open(UUID tenantId, String name, String code, PostalAddress address, BigDecimal capacityM3) {
        return new Hub(tenantId, name, code, address, capacityM3);
    }

    public void moveTo(PostalAddress address) {
        this.address = Objects.requireNonNull(address, "address");
    }

    public boolean isActive() {
        return status == SiteStatus.ACTIVE;
    }

    public void close() {
        this.status = SiteStatus.CLOSED;
    }
}
