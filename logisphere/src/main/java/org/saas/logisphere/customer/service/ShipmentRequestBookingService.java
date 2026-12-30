package org.saas.logisphere.customer.service;

import org.saas.logisphere.customer.dto.BookableRequest;
import org.saas.logisphere.customer.dto.BusinessMember;
import org.saas.logisphere.customer.infrastructure.entity.Address;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.CustomerOrganization;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequest;
import org.saas.logisphere.customer.infrastructure.entity.ShipmentRequestStatus;
import org.saas.logisphere.customer.infrastructure.repository.AddressRepository;
import org.saas.logisphere.customer.infrastructure.repository.CustomerOrganizationRepository;
import org.saas.logisphere.customer.infrastructure.repository.ShipmentRequestRepository;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Côté client de la réservation d'une demande d'expédition (spec 03 US-B2B-04 CA3/CA4), appelé par le module
 * booking <b>dans sa transaction</b> (propagation MANDATORY pour les écritures) : verrouiller les demandes READY,
 * figer l'adresse du destinataire, passer les demandes en BOOKED, ou les libérer si la réservation est refusée.
 * <p>
 * Contrôle d'accès : l'organisation est toujours déduite de l'utilisateur (relue en base), jamais d'un paramètre ;
 * une demande d'une autre organisation renvoie 404 (RG-TR-12).
 */
@Service
@Transactional(readOnly = true)
public class ShipmentRequestBookingService {

    public org.saas.logisphere.customer.dto.AddressView pickupAddress(UUID organizationId, UUID customerId, UUID addressId) {
        var address = organizationId != null ? addresses.findByOrganizationIdAndId(organizationId, addressId)
                : addresses.findByCustomerIdAndId(customerId, addressId);
        return address.map(CustomerService::addressView).orElseThrow(() -> new NotFoundException("Adresse de collecte introuvable"));
    }

    public java.util.Optional<org.saas.logisphere.customer.dto.AddressView> deliveryAddress(UUID organizationId, UUID customerId, UUID addressId) {
        var address = organizationId != null ? addresses.findByOrganizationIdAndId(organizationId, addressId)
                : addresses.findByCustomerIdAndId(customerId, addressId);
        return address.map(CustomerService::addressView);
    }

    /** Taille maximale d'un lot réservé en une fois (transaction courte, verrous peu nombreux). */
    public static final int MAX_BATCH = 100;

    private final ShipmentRequestRepository requests;
    private final CustomerOrganizationRepository organizations;
    private final AddressRepository addresses;
    private final OrganizationAccess access;

    ShipmentRequestBookingService(ShipmentRequestRepository requests, CustomerOrganizationRepository organizations,
                                  AddressRepository addresses, OrganizationAccess access) {
        this.requests = requests;
        this.organizations = organizations;
        this.addresses = addresses;
        this.access = access;
    }

    /** Membre actif (OWNER ou MEMBER) de l'organisation de l'utilisateur ; 403/404 sinon. */
    public BusinessMember requireMember(UUID userId) {
        Customer c = access.requireBusinessMember(userId);
        return new BusinessMember(c.getId(), c.getUserId(), c.getOrganizationId(), c.isOrganizationOwner());
    }

    public org.saas.logisphere.customer.dto.CustomerBookingScope trackingScope(UUID userId) {
        Customer customer = access.requireCustomer(userId);
        if (customer.getType() == org.saas.logisphere.customer.infrastructure.entity.CustomerType.BUSINESS) {
            customer = access.requireBusinessMember(userId);
            if (customer.getOrganizationId() == null) throw new NotFoundException("Organisation introuvable");
        }
        return new org.saas.logisphere.customer.dto.CustomerBookingScope(customer.getId(),
                customer.getType() == org.saas.logisphere.customer.infrastructure.entity.CustomerType.BUSINESS ? customer.getOrganizationId() : null);
    }

    /** Lecture sans verrou d'une demande READY (comparaison des offres avant réservation). */
    public BookableRequest previewReadyRequest(UUID userId, UUID requestId) {
        Customer member = access.requireBusinessMember(userId);
        ShipmentRequest request = requests.findByOrganizationIdAndId(member.getOrganizationId(), requestId)
                .orElseThrow(() -> new NotFoundException("Demande d'expédition introuvable"));
        requireReady(List.of(request));
        return bookable(request, member.getId(), sender(member.getOrganizationId()));
    }

    /**
     * Verrouille les demandes à réserver dans l'ordre des identifiants (pas d'interblocage entre deux lots qui se
     * recouvrent) et vérifie qu'elles sont toutes READY. Une demande absente ou d'une autre organisation → 404 ;
     * une demande déjà réservée ou annulée → 409 {@code REQUEST_NOT_READY} avec ses références.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<BookableRequest> lockReadyRequests(UUID userId, Collection<UUID> requestIds) {
        Customer member = access.requireBusinessMember(userId);
        Set<UUID> ids = Set.copyOf(requestIds);
        if (ids.isEmpty() || ids.size() > MAX_BATCH) {
            throw new DomainException("INVALID_BATCH_SIZE", "Sélectionnez entre 1 et " + MAX_BATCH + " demandes");
        }
        List<ShipmentRequest> locked = requests.lockAllForBooking(member.getOrganizationId(), ids);
        if (locked.size() != ids.size()) {
            throw new NotFoundException("Demande d'expédition introuvable");
        }
        requireReady(locked);
        BookableRequest.SenderAddress sender = sender(member.getOrganizationId());
        return locked.stream().map(r -> bookable(r, member.getId(), sender)).toList();
    }

    /**
     * Copie figée de l'adresse du destinataire pour la réservation (US-CLI-03 CA2 : la réservation garde sa copie ;
     * elle n'entre pas dans le carnet de destinataires).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID snapshotRecipientAddress(BookableRequest request) {
        Address address = addresses.save(Address.ofOrganization(request.organizationId(), new Address.Details(
                request.orderReference(), request.recipientName(), request.recipientPhone(), request.addressLine1(),
                null, request.city(), null, request.postalCode(), request.countryCode(), null)));
        return address.getId();
    }

    /**
     * READY → BOOKED pour chaque demande (déjà verrouillée par {@link #lockReadyRequests} dans la même transaction).
     *
     * @param bookingByRequest réservation créée pour chaque demande
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markBooked(UUID organizationId, Map<UUID, UUID> bookingByRequest) {
        Map<UUID, ShipmentRequest> byId = requests.findAllByOrganizationIdAndIdIn(organizationId,
                        bookingByRequest.keySet()).stream()
                .collect(Collectors.toMap(ShipmentRequest::getId, Function.identity()));
        bookingByRequest.forEach((requestId, bookingId) -> {
            ShipmentRequest request = byId.get(requestId);
            if (request == null) {
                throw new NotFoundException("Demande d'expédition introuvable");
            }
            request.markBooked(bookingId);
        });
    }

    /**
     * La réservation a été refusée, annulée ou a expiré : la demande redevient READY (action système, idempotente).
     * Verrou de la ligne pour ne pas croiser une nouvelle réservation de la même demande.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void releaseRequest(UUID organizationId, UUID requestId, UUID bookingId) {
        requests.lockAllForBooking(organizationId, List.of(requestId)).forEach(r -> r.release(bookingId));
    }

    // ---------------------------------------------------------------- Interne

    private static void requireReady(List<ShipmentRequest> list) {
        List<String> notReady = list.stream().filter(r -> r.getStatus() != ShipmentRequestStatus.READY)
                .map(ShipmentRequest::getOrderReference).sorted().toList();
        if (!notReady.isEmpty()) {
            throw new ConflictException("REQUEST_NOT_READY",
                    "Demandes déjà réservées ou annulées : " + String.join(", ", notReady));
        }
    }

    /** Adresse d'enlèvement : l'adresse de facturation de l'organisation (obligatoire à l'inscription). */
    private BookableRequest.SenderAddress sender(UUID organizationId) {
        CustomerOrganization organization = organizations.findById(organizationId)
                .orElseThrow(() -> new NotFoundException("Organisation introuvable"));
        Address address = organization.getBillingAddressId() == null ? null
                : addresses.findByOrganizationIdAndId(organizationId, organization.getBillingAddressId()).orElse(null);
        if (address == null) {
            throw new DomainException("SENDER_ADDRESS_REQUIRED",
                    "Renseignez l'adresse de l'organisation (page Organisation) : elle sert d'adresse d'enlèvement");
        }
        return new BookableRequest.SenderAddress(address.getId(), address.getCity(), address.getRegion(),
                address.getPostalCode(), address.getCountryCode());
    }

    private static BookableRequest bookable(ShipmentRequest r, UUID customerId, BookableRequest.SenderAddress sender) {
        return new BookableRequest(r.getId(), r.getOrganizationId(), customerId, r.getOrderReference(),
                r.getRecipientName(), r.getRecipientPhone(), r.getAddressLine1(), r.getCity(), r.getPostalCode(),
                r.getCountryCode(), r.getWeightKg(), r.getLengthCm(), r.getWidthCm(), r.getHeightCm(),
                r.getContents(), r.getDeclaredValue(), r.getCodAmount(), r.getCurrency(),
                r.getCarrierStrategy().name(), r.getCarrierTenantId(), sender);
    }
}
