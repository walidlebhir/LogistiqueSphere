package org.saas.logisphere.driver.infrastructure.entity;

import org.saas.logisphere.driver.dto.DriverAvailability;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;
import org.saas.logisphere.shared.domain.TenantOwned;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Chauffeur : un employé du tenant (rôle DRIVER) avec permis et disponibilité.
 * Un transporteur n'accède jamais aux chauffeurs d'un autre tenant.
 */
@Entity
@Table(name = "driver", schema = "driver")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Driver extends AuditableEntity implements TenantOwned {

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "employee_id", nullable = false, unique = true, updatable = false)
    private UUID employeeId;

    @Column(name = "license_number", length = 50)
    private String licenseNumber;

    @Column(name = "license_category", length = 20)
    private String licenseCategory;

    @Column(name = "license_expiry")
    private LocalDate licenseExpiry;

    @Column(name = "current_vehicle_id")
    private UUID currentVehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "availability", nullable = false, length = 20)
    private DriverAvailability availability;

    /** Compétences, liste JSON (ex. ["FRAGILE","ADR","REFRIGERATED"]). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skills", columnDefinition = "jsonb")
    private String skills;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    private Driver(UUID tenantId, UUID employeeId) {
        super(Ids.newId());
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.employeeId = Objects.requireNonNull(employeeId, "employeeId");
        this.availability = DriverAvailability.OFF_DUTY;
    }

    public static Driver enroll(UUID tenantId, UUID employeeId) {
        return new Driver(tenantId, employeeId);
    }

    public void updateLicense(String number, String category, LocalDate expiry) {
        this.licenseNumber = number;
        this.licenseCategory = category;
        this.licenseExpiry = expiry;
    }

    public void updateSkills(String skillsJson) {
        this.skills = skillsJson;
    }

    /** Véhicule habituel (US-FLT-07) : modifiable seulement hors service, sinon le véhicule en cours changerait. */
    public void assignHabitualVehicle(UUID vehicleId) {
        if (availability != DriverAvailability.OFF_DUTY) {
            throw new org.saas.logisphere.shared.domain.ConflictException("DRIVER_ON_DUTY",
                    "Le chauffeur est en service : changez le véhicule au prochain début de service");
        }
        this.currentVehicleId = vehicleId;
    }

    /** Début de service (US-DRV-02) avec le véhicule confirmé ; le permis doit être valide (RG-DRV-03). */
    public void startShift(UUID vehicleId, LocalDate today) {
        if (!hasValidLicenseOn(today)) {
            throw new DomainException("LICENSE_EXPIRED", "Permis expiré ou non renseigné : début de service impossible");
        }
        if (availability == DriverAvailability.ON_MISSION) {
            throw new DomainException("DRIVER_ON_MISSION", "Le chauffeur est déjà en mission");
        }
        this.currentVehicleId = vehicleId;
        this.availability = DriverAvailability.AVAILABLE;
    }

    /**
     * Fin de service (US-DRV-02 CA3) : impossible pendant une mission. Le véhicule reste le véhicule habituel.
     */
    public void endShift() {
        if (availability == DriverAvailability.ON_MISSION) {
            throw new DomainException("DRIVER_ON_MISSION", "Fin de service impossible : une mission est en cours");
        }
        this.availability = DriverAvailability.OFF_DUTY;
    }

    /** Démarrage d'une mission : le chauffeur doit être en service (AVAILABLE). */
    public void startMission() {
        if (availability == DriverAvailability.ON_MISSION) {
            return; // plusieurs arrêts d'une même tournée : idempotent
        }
        if (availability != DriverAvailability.AVAILABLE) {
            throw new DomainException("DRIVER_OFF_DUTY", "Commencez votre service avant de démarrer une mission");
        }
        this.availability = DriverAvailability.ON_MISSION;
    }

    /** Fin de mission : le chauffeur redevient disponible (s'il était en mission). */
    public void finishMission() {
        if (availability == DriverAvailability.ON_MISSION) {
            this.availability = DriverAvailability.AVAILABLE;
        }
    }

    public boolean hasValidLicenseOn(LocalDate day) {
        return licenseExpiry != null && !licenseExpiry.isBefore(day);
    }
}
