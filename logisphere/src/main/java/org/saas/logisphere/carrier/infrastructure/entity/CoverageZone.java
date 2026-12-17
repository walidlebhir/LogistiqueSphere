package org.saas.logisphere.carrier.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.IsoCodes;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.util.Objects;
import java.util.UUID;

/**
 * Zone desservie (ou explicitement exclue) par un transporteur : pays, région, ville, codes postaux.
 * Le polygone géographique (PostGIS) sera ajouté avec l'extension spatiale.
 */
@Entity
@Table(name = "coverage_zone", schema = "carrier")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CoverageZone extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "region", length = 100)
    private String region;

    @Column(name = "city", length = 100)
    private String city;

    /** Liste JSON de codes postaux, ex. ["20000","20250"]. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "postal_codes", columnDefinition = "jsonb")
    private String postalCodes;

    @Column(name = "excluded", nullable = false)
    private boolean excluded;

    private CoverageZone(UUID tenantId, String name, String countryCode, String region, String city,
                         String postalCodesJson, boolean excluded) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.name = Objects.requireNonNull(name, "name");
        this.countryCode = IsoCodes.requireCountry(countryCode);
        this.region = region;
        this.city = city;
        this.postalCodes = postalCodesJson;
        this.excluded = excluded;
    }

    public static CoverageZone define(UUID tenantId, String name, String countryCode, String region, String city,
                                      String postalCodesJson, boolean excluded) {
        return new CoverageZone(tenantId, name, countryCode, region, city, postalCodesJson, excluded);
    }
}
