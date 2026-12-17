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

/** Agence du transporteur (accueil, dépôt, point relais). Code unique par tenant. */
@Entity
@Table(name = "agency", schema = "carrier",
        uniqueConstraints = @UniqueConstraint(name = "uq_agency_tenant_code", columnNames = {"tenant_id", "code"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Agency extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "code", nullable = false, length = 30)
    private String code;

    @Embedded
    private PostalAddress address;

    /** Point relais où les clients peuvent déposer ou retirer des colis. */
    @Column(name = "relay_point", nullable = false)
    private boolean relayPoint;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SiteStatus status;

    private Agency(UUID tenantId, String name, String code, PostalAddress address, boolean relayPoint) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.name = Objects.requireNonNull(name, "name");
        this.code = Objects.requireNonNull(code, "code");
        this.address = Objects.requireNonNull(address, "address");
        this.relayPoint = relayPoint;
        this.status = SiteStatus.ACTIVE;
    }

    public static Agency open(UUID tenantId, String name, String code, PostalAddress address, boolean relayPoint) {
        return new Agency(tenantId, name, code, address, relayPoint);
    }

    public void moveTo(PostalAddress address) {
        this.address = Objects.requireNonNull(address, "address");
    }

    public void rename(String name, boolean relayPoint) {
        this.name = Objects.requireNonNull(name, "name");
        this.relayPoint = relayPoint;
    }

    public boolean isActive() {
        return status == SiteStatus.ACTIVE;
    }

    public void close() {
        this.status = SiteStatus.CLOSED;
    }
}
