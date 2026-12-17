package org.saas.logisphere.customer.service;

import org.saas.logisphere.customer.dto.AccountData;
import org.saas.logisphere.customer.dto.AddressData;
import org.saas.logisphere.customer.dto.AddressView;
import org.saas.logisphere.customer.dto.CustomerProfile;
import org.saas.logisphere.customer.dto.CustomerRegistered;
import org.saas.logisphere.customer.dto.MemberView;
import org.saas.logisphere.customer.dto.OrganizationView;
import org.saas.logisphere.customer.dto.RegisterBusiness;
import org.saas.logisphere.customer.dto.RegisterIndividual;
import org.saas.logisphere.customer.dto.UpdateOrganization;
import org.saas.logisphere.customer.infrastructure.entity.Address;
import org.saas.logisphere.customer.infrastructure.entity.BusinessType;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.CustomerOrganization;
import org.saas.logisphere.customer.infrastructure.entity.MembershipStatus;
import org.saas.logisphere.customer.infrastructure.entity.OrganizationRole;
import org.saas.logisphere.customer.infrastructure.repository.AddressRepository;
import org.saas.logisphere.customer.infrastructure.repository.CustomerOrganizationRepository;
import org.saas.logisphere.customer.infrastructure.repository.CustomerRepository;
import org.saas.logisphere.identity.dto.InvitedUser;
import org.saas.logisphere.identity.dto.NewUser;
import org.saas.logisphere.identity.dto.UserView;
import org.saas.logisphere.identity.service.IdentityService;
import org.saas.logisphere.shared.domain.AuditRecord;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.GeoPoint;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Inscription et gestion des clients marketplace. Un client est soit un particulier (INDIVIDUAL),
 * soit membre d'une organisation B2B (BUSINESS, rôle OWNER ou MEMBER). L'inscription crée le compte
 * utilisateur via {@link IdentityService} dans la même transaction : en cas d'échec rien n'est conservé.
 * <p>
 * Organisation B2B (spec 03, US-B2B-01/02) : l'OWNER gère l'identité légale, la facturation et les collaborateurs ;
 * une organisation garde toujours au moins un OWNER actif ; un membre retiré perd l'accès mais ses réservations
 * restent à l'organisation. Les contrôles d'accès passent par {@link OrganizationAccess}.
 */
@Service
@Transactional
public class CustomerService {

    private final CustomerRepository customers;
    private final CustomerOrganizationRepository organizations;
    private final AddressRepository addresses;
    private final IdentityService identity;
    private final OrganizationAccess access;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final CustomerValidator domain = new CustomerValidator();

    CustomerService(CustomerRepository customers, CustomerOrganizationRepository organizations,
                    AddressRepository addresses, IdentityService identity, OrganizationAccess access,
                    ApplicationEventPublisher events, Clock clock) {
        this.customers = customers;
        this.organizations = organizations;
        this.addresses = addresses;
        this.identity = identity;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- Inscription

    public CustomerProfile registerIndividual(RegisterIndividual command) {
        UUID userId = identity.registerUser(newUser(command.account()));
        Customer customer = customers.save(Customer.individual(userId, command.marketingConsent()));
        publishRegistered(customer);
        return profile(customer);
    }

    /**
     * Inscription d'un client professionnel (US-B2B-01) : compte du responsable, organisation (raison sociale,
     * ICE / TVA, email et adresse de facturation, type d'activité) et profil OWNER, dans une seule transaction.
     * Parcours séparé de l'inscription transporteur : aucun tenant n'est créé.
     */
    public CustomerProfile registerBusiness(RegisterBusiness command) {
        AddressData billing = Objects.requireNonNull(command.billingAddress(), "billingAddress");
        String legalName = domain.requireLegalName(command.legalName());
        String taxId = domain.normalizeTaxId(command.taxId(), billing.countryCode());
        String billingEmail = domain.normalizeBillingEmail(command.billingEmail());
        BusinessType businessType = businessType(command.businessType(), BusinessType.COMPANY);

        UUID userId = identity.registerUser(newUser(command.owner()));
        CustomerOrganization organization = organizations.save(
                CustomerOrganization.create(legalName, taxId, billingEmail, businessType));
        Address billingAddress = addresses.save(Address.ofOrganization(organization.getId(), details(billing)));
        organization.changeBilling(billingEmail, billingAddress.getId());
        Customer owner = customers.save(Customer.businessMember(userId, organization.getId(), OrganizationRole.OWNER,
                command.marketingConsent()));
        publishRegistered(owner);
        audit(owner, "B2B_ORGANIZATION_CREATED", "CUSTOMER_ORGANIZATION", organization.getId(),
                Map.of("businessType", businessType.name()));
        return profile(owner);
    }

    public CustomerProfile createIndividualProfile(UUID userId, boolean marketingConsent) {
        if (customers.existsByUserId(userId)) {
            throw new ConflictException("Un profil client existe déjà pour ce compte");
        }
        Customer customer = customers.save(Customer.individual(userId, marketingConsent));
        publishRegistered(customer);
        return profile(customer);
    }

    // ---------------------------------------------------------------- Profil

    @Transactional(readOnly = true)
    public CustomerProfile myProfile(UUID userId) {
        return profile(access.requireCustomer(userId));
    }

    public CustomerProfile updateMarketingConsent(UUID userId, boolean consent) {
        Customer customer = access.requireCustomer(userId);
        customer.changeMarketingConsent(consent);
        return profile(customer);
    }

    // ---------------------------------------------------------------- Organisation (US-B2B-01)

    /** Organisation de l'appelant (OWNER ou MEMBER actif). */
    @Transactional(readOnly = true)
    public OrganizationView myOrganization(UUID userId) {
        Customer member = access.requireBusinessMember(userId);
        return organizationView(requireOrganization(member.getOrganizationId()));
    }

    /**
     * Identité légale et facturation (OWNER). Une nouvelle adresse de facturation crée une nouvelle adresse :
     * l'ancienne reste référencée par les factures déjà émises.
     */
    public CustomerProfile updateOrganization(UUID userId, UpdateOrganization command) {
        Customer owner = access.requireOwner(userId);
        CustomerOrganization organization = requireOrganization(owner.getOrganizationId());
        String country = command.billingAddress() != null ? command.billingAddress().countryCode()
                : organization.getBillingAddressId() == null ? "MA"
                : addresses.findById(organization.getBillingAddressId()).map(Address::getCountryCode).orElse("MA");
        organization.updateLegalDetails(domain.requireLegalName(command.legalName()),
                domain.normalizeTaxId(command.taxId(), country));
        UUID billingAddressId = organization.getBillingAddressId();
        if (command.billingAddress() != null) {
            billingAddressId = addresses.save(Address.ofOrganization(organization.getId(),
                    details(command.billingAddress()))).getId();
        }
        organization.changeBilling(domain.normalizeBillingEmail(command.billingEmail()), billingAddressId);
        if (command.businessType() != null) {
            organization.changeBusinessType(businessType(command.businessType(), organization.getBusinessType()));
        }
        audit(owner, "B2B_ORGANIZATION_UPDATED", "CUSTOMER_ORGANIZATION", organization.getId(), Map.of());
        return profile(owner);
    }

    // ---------------------------------------------------------------- Collaborateurs (US-B2B-02)

    /**
     * Invite un collaborateur par email (OWNER). L'invité crée son compte via le lien d'activation, ou relie son
     * compte global existant, et devient MEMBER. Un ancien membre retiré de la même organisation est réintégré.
     */
    public MemberView inviteMember(UUID userId, String email, String locale) {
        Customer owner = access.requireOwner(userId);
        InvitedUser invited = identity.inviteUser(email, locale == null ? "fr" : locale);
        Customer member = customers.findByUserId(invited.userId())
                .map(existing -> reinstateOrReject(existing, owner.getOrganizationId()))
                .orElseGet(() -> {
                    Customer created = customers.save(Customer.businessMember(invited.userId(),
                            owner.getOrganizationId(), OrganizationRole.MEMBER, false));
                    publishRegistered(created);
                    return created;
                });
        audit(owner, "B2B_MEMBER_INVITED", "CUSTOMER", member.getId(), Map.of("newAccount", invited.newAccount()));
        return memberView(member, identity.findUser(member.getUserId()).orElse(null));
    }

    /** Membres de l'organisation : propriétaires et membres actifs d'abord, puis membres retirés (OWNER). */
    @Transactional(readOnly = true)
    public List<MemberView> listMembers(UUID userId) {
        Customer owner = access.requireOwner(userId);
        List<Customer> members = customers.findAllByOrganizationId(owner.getOrganizationId());
        Map<UUID, UserView> users = identity.findUsers(members.stream().map(Customer::getUserId).toList()).stream()
                .collect(Collectors.toMap(UserView::id, Function.identity()));
        return members.stream()
                .sorted(Comparator.comparing((Customer m) -> m.getMembershipStatus() != MembershipStatus.ACTIVE)
                        .thenComparing(m -> m.getOrgRole() != OrganizationRole.OWNER))
                .map(m -> memberView(m, users.get(m.getUserId()))).toList();
    }

    /**
     * Change le rôle d'un membre (OWNER). Une organisation doit toujours garder au moins un OWNER actif (CA3) :
     * le dernier OWNER ne peut pas être rétrogradé.
     */
    public MemberView changeMemberRole(UUID userId, UUID memberId, String role) {
        Customer owner = access.requireOwner(userId);
        Customer member = requireMember(owner.getOrganizationId(), memberId);
        OrganizationRole target = organizationRole(role);
        if (member.getOrgRole() == OrganizationRole.OWNER && target == OrganizationRole.MEMBER) {
            requireAnotherOwner(owner.getOrganizationId());
        }
        member.changeRole(target);
        audit(owner, "B2B_MEMBER_ROLE_CHANGED", "CUSTOMER", member.getId(), Map.of("role", target.name()));
        return memberView(member, identity.findUser(member.getUserId()).orElse(null));
    }

    /**
     * Retire un membre (OWNER) : il perd l'accès immédiatement, ses réservations restent à l'organisation (CA2).
     * Le dernier OWNER actif ne peut pas être retiré (CA3).
     */
    public MemberView removeMember(UUID userId, UUID memberId) {
        Customer owner = access.requireOwner(userId);
        Customer member = requireMember(owner.getOrganizationId(), memberId);
        if (member.getOrgRole() == OrganizationRole.OWNER && member.getMembershipStatus() == MembershipStatus.ACTIVE) {
            requireAnotherOwner(owner.getOrganizationId());
        }
        member.removeFromOrganization(clock.instant());
        audit(owner, "B2B_MEMBER_REMOVED", "CUSTOMER", member.getId(), Map.of());
        return memberView(member, identity.findUser(member.getUserId()).orElse(null));
    }

    // ---------------------------------------------------------------- Adresses

    public AddressView addAddress(UUID userId, AddressData data) {
        Customer customer = access.requireCustomer(userId);
        Address address;
        if (customer.getOrganizationId() != null) {
            access.requireBusinessMember(userId); // un membre retiré n'écrit plus dans l'organisation
            address = Address.ofOrganization(customer.getOrganizationId(), details(data));
        } else {
            address = Address.ofCustomer(customer.getId(), details(data));
        }
        return addressView(addresses.save(address));
    }

    @Transactional(readOnly = true)
    public List<AddressView> listAddresses(UUID userId) {
        Customer customer = access.requireCustomer(userId);
        List<Address> list;
        if (customer.getOrganizationId() != null) {
            access.requireBusinessMember(userId);
            list = addresses.findAllByOrganizationId(customer.getOrganizationId());
        } else {
            list = addresses.findAllByCustomerId(customer.getId());
        }
        return list.stream().filter(a -> !a.isArchived()).map(CustomerService::addressView).toList();
    }

    // ---------------------------------------------------------------- Interne

    private Customer reinstateOrReject(Customer existing, UUID organizationId) {
        boolean sameOrganization = organizationId.equals(existing.getOrganizationId());
        if (sameOrganization && existing.getMembershipStatus() == MembershipStatus.REMOVED) {
            existing.reinstate();
            return existing;
        }
        if (sameOrganization) {
            throw new ConflictException("ALREADY_MEMBER", "Cette personne fait déjà partie de l'organisation");
        }
        throw new ConflictException("CUSTOMER_PROFILE_EXISTS",
                "Cette personne a déjà un profil client (particulier ou autre organisation)");
    }

    private Customer requireMember(UUID organizationId, UUID memberId) {
        return customers.findByOrganizationIdAndId(organizationId, memberId)
                .orElseThrow(() -> new NotFoundException("Membre introuvable"));
    }

    private void requireAnotherOwner(UUID organizationId) {
        long owners = customers.countByOrganizationIdAndOrgRoleAndMembershipStatus(organizationId,
                OrganizationRole.OWNER, MembershipStatus.ACTIVE);
        if (owners <= 1) {
            throw new DomainException("LAST_OWNER", "L'organisation doit garder au moins un propriétaire (OWNER)");
        }
    }

    private CustomerOrganization requireOrganization(UUID organizationId) {
        return organizations.findById(organizationId)
                .orElseThrow(() -> new NotFoundException("Organisation introuvable"));
    }

    private static BusinessType businessType(String value, BusinessType fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return BusinessType.valueOf(value.strip());
        } catch (IllegalArgumentException e) {
            throw new DomainException("INVALID_BUSINESS_TYPE", "Type d'activité inconnu : " + value);
        }
    }

    private static OrganizationRole organizationRole(String value) {
        try {
            return OrganizationRole.valueOf(Objects.requireNonNull(value, "role").strip());
        } catch (IllegalArgumentException e) {
            throw new DomainException("INVALID_ROLE", "Rôle inconnu : " + value);
        }
    }

    private void publishRegistered(Customer customer) {
        events.publishEvent(new CustomerRegistered(customer.getId(), customer.getUserId(),
                customer.getType().name(), clock.instant()));
    }

    /** Journal d'audit (RG-TR-60) : actions sensibles de l'organisation, sans donnée personnelle. */
    private void audit(Customer actor, String action, String entityType, UUID entityId, Map<String, Object> details) {
        Map<String, Object> all = new HashMap<>(details);
        all.put("organizationId", actor.getOrganizationId());
        events.publishEvent(new AuditRecord(null, actor.getUserId(), action, entityType, entityId, all));
    }

    private static NewUser newUser(AccountData account) {
        Objects.requireNonNull(account, "account");
        return new NewUser(account.email(), account.password(), account.firstName(), account.lastName(),
                account.phone(), account.locale() == null ? "fr" : account.locale());
    }

    static Address.Details details(AddressData a) {
        GeoPoint location = a.latitude() == null && a.longitude() == null ? null
                : new GeoPoint(a.latitude(), a.longitude());
        return new Address.Details(a.label(), a.contactName(), a.contactPhone(), a.line1(), a.line2(), a.city(),
                a.region(), a.postalCode(), a.countryCode(), location);
    }

    private OrganizationView organizationView(CustomerOrganization o) {
        AddressView billing = o.getBillingAddressId() == null ? null
                : addresses.findById(o.getBillingAddressId()).map(CustomerService::addressView).orElse(null);
        return new OrganizationView(o.getId(), o.getLegalName(), o.getTaxId(), o.getBillingEmail(),
                o.getBillingAddressId(), o.getBusinessType().name(), billing);
    }

    private CustomerProfile profile(Customer c) {
        UserView user = identity.findUser(c.getUserId()).orElse(null);
        // Un membre retiré ne voit plus les données de l'organisation.
        OrganizationView organization = c.getOrganizationId() == null
                || c.getMembershipStatus() != MembershipStatus.ACTIVE ? null
                : organizations.findById(c.getOrganizationId()).map(this::organizationView).orElse(null);
        return new CustomerProfile(c.getId(), c.getUserId(),
                user == null ? null : user.email(),
                user == null ? null : user.firstName(),
                user == null ? null : user.lastName(),
                c.getType().name(), c.getOrgRole() == null ? null : c.getOrgRole().name(),
                c.isMarketingConsent(), organization, c.getMembershipStatus().name());
    }

    private static MemberView memberView(Customer c, UserView user) {
        return new MemberView(c.getId(), c.getUserId(),
                user == null ? null : user.email(),
                user == null ? null : user.firstName(),
                user == null ? null : user.lastName(),
                c.getOrgRole() == null ? null : c.getOrgRole().name(),
                user == null ? null : user.status(),
                c.getMembershipStatus().name(), c.getRemovedAt());
    }

    static AddressView addressView(Address a) {
        return new AddressView(a.getId(), a.getLabel(), a.getContactName(), a.getContactPhone(), a.getLine1(),
                a.getLine2(), a.getCity(), a.getRegion(), a.getPostalCode(), a.getCountryCode(),
                a.getLocation() == null ? null : a.getLocation().latitude(),
                a.getLocation() == null ? null : a.getLocation().longitude(),
                a.isFavorite());
    }
}
