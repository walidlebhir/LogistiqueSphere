package org.saas.logisphere.tenant.service;

import org.saas.logisphere.shared.domain.NotFoundException;

import org.saas.logisphere.tenant.dto.EmployeeView;
import org.saas.logisphere.tenant.dto.InviteEmployee;
import org.saas.logisphere.tenant.dto.MyTenantView;
import org.saas.logisphere.tenant.dto.ProvisionTenant;
import org.saas.logisphere.tenant.dto.TenantMembership;
import org.saas.logisphere.tenant.dto.TenantView;
import org.saas.logisphere.tenant.dto.UpdateSettings;

import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.identity.dto.InvitedUser;
import org.saas.logisphere.identity.dto.UserView;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.tenant.dto.EmployeeRole;
import org.saas.logisphere.tenant.dto.TenantProvisioned;
import org.saas.logisphere.tenant.dto.TenantRegistered;
import org.saas.logisphere.tenant.dto.TenantStatusChanged;
import org.saas.logisphere.tenant.infrastructure.entity.Employee;
import org.saas.logisphere.tenant.infrastructure.entity.SuspensionReason;
import org.saas.logisphere.tenant.infrastructure.entity.EmployeeStatus;
import org.saas.logisphere.tenant.infrastructure.entity.Tenant;
import org.saas.logisphere.tenant.infrastructure.entity.TenantSettings;
import org.saas.logisphere.tenant.infrastructure.entity.TenantStatus;
import org.saas.logisphere.tenant.infrastructure.repository.EmployeeRepository;
import org.saas.logisphere.tenant.infrastructure.repository.TenantRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service du module tenant : entreprises transporteurs et employés. Utilisé par l'application Business
 * (TenantController), par Odoo (TenantInternalController) et par les autres modules (carrier…).
 * Toute action dans un tenant passe par {@link #requireMembership}.
 */
@Service
@Transactional
public class TenantService {

    private final TenantRepository tenants;
    private final EmployeeRepository employees;
    private final IdentityService identity;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final TenantRoles domain = new TenantRoles();

    TenantService(TenantRepository tenants, EmployeeRepository employees, IdentityService identity,
                             ApplicationEventPublisher events, Clock clock) {
        this.tenants = tenants;
        this.employees = employees;
        this.identity = identity;
        this.events = events;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- Appelé par les autres modules
    public UUID registerPendingTenant(String companyName, UUID adminUserId) {
        Instant now = clock.instant();
        Tenant tenant = tenants.save(Tenant.register(companyName, now));
        employees.save(Employee.founder(tenant.getId(), adminUserId, now));
        events.publishEvent(new TenantRegistered(tenant.getId(), tenant.getName(), adminUserId, now));
        return tenant.getId();
    }

    @Transactional(readOnly = true)
    public TenantMembership requireMembership(UUID tenantId, UUID userId, EmployeeRole... allowedRoles) {
        Employee employee = employees.findByTenantIdAndUserId(tenantId, userId)
                .filter(Employee::isActive)
                .orElseThrow(() -> new NotFoundException("Introuvable : " + tenantId));
        if (!domain.isAllowed(employee.getRole(), Arrays.asList(allowedRoles))) {
            throw new ForbiddenOperationException("Rôle insuffisant pour cette action");
        }
        Tenant tenant = tenants.findById(tenantId).orElseThrow(() -> new NotFoundException("Introuvable : " + tenantId));
        return new TenantMembership(tenantId, userId, employee.getRole(), employee.getAgencyId(),
                tenant.getStatus().name(), employee.getId());
    }

    /**
     * Fiche d'un employé du tenant, pour les autres modules (ex. driver vérifie qu'un chauffeur est bien
     * un employé DRIVER du même tenant). Vide si l'employé n'existe pas ou appartient à un autre tenant.
     * L'appelant doit avoir vérifié lui-même l'appartenance de l'utilisateur courant.
     */
    @Transactional(readOnly = true)
    public java.util.Optional<EmployeeView> findEmployee(UUID tenantId, UUID employeeId) {
        return employees.findByIdAndTenantId(employeeId, tenantId).map(this::employeeView);
    }

    /** Fiches de plusieurs employés d'un même tenant (les identifiants d'un autre tenant sont ignorés). */
    @Transactional(readOnly = true)
    public List<EmployeeView> findEmployees(UUID tenantId, java.util.Collection<UUID> employeeIds) {
        if (employeeIds.isEmpty()) {
            return List.of();
        }
        List<Employee> list = employees.findAllByTenantIdAndIdIn(tenantId, employeeIds);
        Map<UUID, UserView> users = identity.findUsers(list.stream().map(Employee::getUserId).toList()).stream()
                .collect(Collectors.toMap(UserView::id, Function.identity()));
        return list.stream().map(e -> employeeView(e, users.get(e.getUserId()))).toList();
    }

    @Transactional(readOnly = true)
    public boolean isActive(UUID tenantId) {
        return tenants.findById(tenantId).map(Tenant::isActive).orElse(false);
    }

    /**
     * Sous-ensemble des tenants actifs parmi {@code tenantIds}, en <b>une seule requête</b>
     * (évite le N+1 d'un appel {@link #isActive(UUID)} par transporteur dans les listes publiques).
     */
    @Transactional(readOnly = true)
    public java.util.Set<UUID> activeTenantIds(java.util.Collection<UUID> tenantIds) {
        if (tenantIds == null || tenantIds.isEmpty()) {
            return java.util.Set.of();
        }
        return tenants.findAllByIdIn(tenantIds).stream().filter(Tenant::isActive).map(Tenant::getId)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Only company names, for bookings whose ownership the caller has already verified. */
    @Transactional(readOnly = true)
    public Map<UUID, String> namesForAuthorizedBookings(java.util.Collection<UUID> tenantIds) {
        if (tenantIds.isEmpty()) return Map.of();
        return tenants.findAllByIdIn(tenantIds).stream().collect(Collectors.toMap(Tenant::getId, Tenant::getName));
    }

    // ---------------------------------------------------------------- Application Business

    @Transactional(readOnly = true)
    public List<MyTenantView> listMyTenants(UUID userId) {
        List<Employee> memberships = employees.findAllByUserId(userId).stream()
                .filter(e -> e.getStatus() != EmployeeStatus.DISABLED)
                .toList();
        Map<UUID, Tenant> byId = tenants.findAllByIdIn(memberships.stream().map(Employee::getTenantId).toList())
                .stream().collect(Collectors.toMap(Tenant::getId, Function.identity()));
        return memberships.stream()
                .filter(e -> byId.containsKey(e.getTenantId()))
                .map(e -> {
                    Tenant t = byId.get(e.getTenantId());
                    return new MyTenantView(t.getId(), t.getName(), t.getStatus().name(), e.getRole(), e.getStatus().name(), e.getAgencyId());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public TenantView getTenant(UUID userId, UUID tenantId) {
        requireMembership(tenantId, userId);
        return view(requireTenant(tenantId));
    }
    public TenantView updateSettings(UUID userId, UUID tenantId, UpdateSettings command) {
        requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Tenant tenant = requireTenant(tenantId);
        tenant.updateSettings(new TenantSettings(command.defaultCurrency(), command.timezone(),
                command.defaultLocale(), command.autoAcceptBookings()));
        return view(tenant);
    }
    public TenantView resubmit(UUID userId, UUID tenantId, String correctedName) {
        requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Tenant tenant = requireTenant(tenantId);
        if (correctedName != null && !correctedName.isBlank()) {
            tenant.rename(correctedName);
        }
        changeStatus(tenant, t -> t.resubmit(clock.instant()));
        return view(tenant);
    }
    public EmployeeView inviteEmployee(UUID userId, UUID tenantId, InviteEmployee command) {
        requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Tenant tenant = requireTenant(tenantId);
        if (!tenant.isActive()) {
            throw new ConflictException("L'entreprise doit être validée et active pour inviter des employés");
        }
        InvitedUser invited = identity.inviteUser(command.email(), command.locale() == null ? "fr" : command.locale());
        Employee employee = employees.findByTenantIdAndUserId(tenantId, invited.userId()).orElse(null);
        if (employee != null) {
            throw new ConflictException("Cette personne fait déjà partie de l'entreprise");
        }
        employee = employees.save(Employee.invite(tenantId, invited.userId(),
                Objects.requireNonNull(command.role(), "role"), command.agencyId(), clock.instant()));
        return employeeView(employee);
    }

    @Transactional(readOnly = true)
    public List<EmployeeView> listEmployees(UUID userId, UUID tenantId) {
        requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        List<Employee> list = employees.findAllByTenantIdOrderByInvitedAtAsc(tenantId);
        Map<UUID, UserView> users = identity.findUsers(list.stream().map(Employee::getUserId).toList()).stream()
                .collect(Collectors.toMap(UserView::id, Function.identity()));
        return list.stream().map(e -> employeeView(e, users.get(e.getUserId()))).toList();
    }
    public EmployeeView changeEmployeeRole(UUID userId, UUID tenantId, UUID employeeId, EmployeeRole role, UUID agencyId) {
        requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Employee employee = requireEmployee(tenantId, employeeId);
        if (employee.isActiveAdmin() && role != EmployeeRole.ADMIN) {
            ensureAnotherAdminRemains(tenantId);
        }
        employee.changeRole(Objects.requireNonNull(role, "role"), agencyId);
        return employeeView(employee);
    }
    public EmployeeView disableEmployee(UUID userId, UUID tenantId, UUID employeeId) {
        requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Employee employee = requireEmployee(tenantId, employeeId);
        if (employee.isActiveAdmin()) {
            ensureAnotherAdminRemains(tenantId);
        }
        employee.disable();
        return employeeView(employee);
    }
    public EmployeeView reactivateEmployee(UUID userId, UUID tenantId, UUID employeeId) {
        requireMembership(tenantId, userId, EmployeeRole.ADMIN);
        Employee employee = requireEmployee(tenantId, employeeId);
        employee.reactivate(clock.instant());
        return employeeView(employee);
    }
    public EmployeeView acceptInvitation(UUID userId, UUID tenantId) {
        Employee employee = employees.findByTenantIdAndUserId(tenantId, userId)
                .filter(Employee::isInvited)
                .orElseThrow(() -> new NotFoundException("Introuvable : " + tenantId));
        employee.acceptInvitation(clock.instant());
        return employeeView(employee);
    }
    public void activatePendingMemberships(UUID userId) {
        Instant now = clock.instant();
        employees.findAllByUserIdAndStatus(userId, EmployeeStatus.INVITED)
                .forEach(e -> e.acceptInvitation(now));
    }

    // ---------------------------------------------------------------- Odoo (API interne)

    @Transactional(readOnly = true)
    public List<TenantView> listPendingRegistrations() {
        return tenants.findAllByStatusOrderBySubmittedAtAsc(TenantStatus.UNDER_REVIEW).stream()
                .map(TenantService::view).toList();
    }
    public TenantView provision(ProvisionTenant command) {
        var existing = tenants.findByProvisioningKey(command.provisioningKey());
        if (existing.isPresent()) {
            return view(existing.get());
        }
        if (tenants.findByOdooRef(command.odooRef()).isPresent()) {
            throw new ConflictException("Référence Odoo déjà rattachée à un autre tenant");
        }
        Instant now = clock.instant();
        Tenant tenant = tenants.save(Tenant.provision(command.odooRef(), command.name(), command.provisioningKey()));
        InvitedUser admin = identity.inviteUser(command.adminEmail(),
                command.adminLocale() == null ? "fr" : command.adminLocale());
        employees.save(Employee.invite(tenant.getId(), admin.userId(), EmployeeRole.ADMIN, null, now));
        changeStatus(tenant, t -> t.activate(now));
        events.publishEvent(new TenantProvisioned(tenant.getId(), tenant.getOdooRef(), tenant.getName(), now));
        return view(tenant);
    }
    public TenantView approve(UUID tenantId, String odooRef) {
        Tenant tenant = requireTenant(tenantId);
        if (tenant.isActive() && Objects.equals(tenant.getOdooRef(), odooRef)) {
            return view(tenant);
        }
        tenants.findByOdooRef(odooRef).filter(other -> !other.getId().equals(tenantId)).ifPresent(other -> {
            throw new ConflictException("Référence Odoo déjà rattachée à un autre tenant");
        });
        Instant now = clock.instant();
        changeStatus(tenant, t -> t.approve(odooRef, now));
        events.publishEvent(new TenantProvisioned(tenant.getId(), tenant.getOdooRef(), tenant.getName(), now));
        return view(tenant);
    }
    public TenantView reject(UUID tenantId, String reason) {
        Tenant tenant = requireTenant(tenantId);
        changeStatus(tenant, t -> t.reject(reason));
        return view(tenant);
    }
    /** Fiche d'un tenant pour Odoo (supervision, vérification après provisioning). 404 si inconnu. */
    @Transactional(readOnly = true)
    public TenantView getTenantForOdoo(UUID tenantId) {
        return view(requireTenant(tenantId));
    }

    public TenantView suspend(UUID tenantId) {
        return suspend(tenantId, null);
    }

    /**
     * Suspension demandée par Odoo (US-LFA-08, RG-LFA-05). Rejouable : l'état cible déjà atteint ne publie
     * aucun nouvel événement. Les expéditions en cours ne sont pas touchées ; seules les nouvelles réservations
     * sont bloquées ({@link #isActive}).
     *
     * @param reason UNPAID, NON_COMPLIANCE, SANCTION ou OTHER ({@code null} = OTHER)
     */
    public TenantView suspend(UUID tenantId, String reason) {
        Tenant tenant = requireTenant(tenantId);
        SuspensionReason motif = suspensionReason(reason);
        changeStatus(tenant, t -> t.suspend(clock.instant(), motif));
        return view(tenant);
    }

    /** Réactivation (régularisation) demandée par Odoo. Rejouable sur un tenant déjà actif. */
    public TenantView reactivate(UUID tenantId) {
        Tenant tenant = requireTenant(tenantId);
        changeStatus(tenant, t -> t.activate(clock.instant()));
        return view(tenant);
    }

    /** Clôture (résiliation) demandée par Odoo : état final, données conservées (US-LFA-08 CA3). Rejouable. */
    public TenantView close(UUID tenantId) {
        Tenant tenant = requireTenant(tenantId);
        changeStatus(tenant, t -> t.close(clock.instant()));
        return view(tenant);
    }

    /** Vérifie qu'un tenant existe (pour les autres modules, ex. réception des droits Odoo). 404 sinon. */
    @Transactional(readOnly = true)
    public void requireExists(UUID tenantId) {
        requireTenant(tenantId);
    }

    // ---------------------------------------------------------------- Interne

    /** Applique une transition et publie TenantStatusChanged si le statut a réellement changé. */
    private void changeStatus(Tenant tenant, Consumer<Tenant> transition) {
        TenantStatus before = tenant.getStatus();
        transition.accept(tenant);
        if (before != tenant.getStatus()) {
            events.publishEvent(new TenantStatusChanged(tenant.getId(), before.name(),
                    tenant.getStatus().name(), clock.instant()));
        }
    }

    private void ensureAnotherAdminRemains(UUID tenantId) {
        long admins = employees.countByTenantIdAndRoleAndStatus(tenantId, EmployeeRole.ADMIN, EmployeeStatus.ACTIVE);
        if (admins <= 1) {
            throw new ConflictException("L'entreprise doit garder au moins un administrateur actif");
        }
    }

    private static SuspensionReason suspensionReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return SuspensionReason.OTHER;
        }
        try {
            return SuspensionReason.valueOf(reason.strip().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new org.saas.logisphere.shared.domain.DomainException("Motif de suspension inconnu : " + reason);
        }
    }

    private Tenant requireTenant(UUID tenantId) {
        return tenants.findById(tenantId).orElseThrow(() -> new NotFoundException("Introuvable : " + tenantId));
    }

    private Employee requireEmployee(UUID tenantId, UUID employeeId) {
        return employees.findByIdAndTenantId(employeeId, tenantId)
                .orElseThrow(() -> new NotFoundException("Introuvable : " + employeeId));
    }

    private EmployeeView employeeView(Employee e) {
        return employeeView(e, identity.findUser(e.getUserId()).orElse(null));
    }

    private static EmployeeView employeeView(Employee e, UserView user) {
        return new EmployeeView(e.getId(), e.getUserId(),
                user == null ? null : user.email(),
                user == null ? null : user.firstName(),
                user == null ? null : user.lastName(),
                e.getRole(), e.getAgencyId(), e.getStatus().name(), e.getInvitedAt(), e.getJoinedAt());
    }

    private static TenantView view(Tenant t) {
        TenantSettings s = t.getSettings();
        return new TenantView(t.getId(), t.getName(), t.getStatus().name(), t.getOdooRef(), t.getRejectionReason(),
                t.getSubmittedAt(), t.getActivatedAt(), s.defaultCurrency(), s.timezone(), s.defaultLocale(),
                s.autoAcceptBookings(),
                t.getSuspensionReason() == null ? null : t.getSuspensionReason().name());
    }
}
