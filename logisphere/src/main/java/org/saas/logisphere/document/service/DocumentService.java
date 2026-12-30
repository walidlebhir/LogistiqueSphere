package org.saas.logisphere.document.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.saas.logisphere.booking.service.BookingService;
import org.saas.logisphere.shipment.service.ShipmentService;
import org.saas.logisphere.shared.domain.ConflictException;
import java.util.UUID;

/**
 * Service métier du module document, appelé par le contrôleur et par les autres modules.
 * <p>
 * Pour chaque opération : ouvrir la transaction ({@code @Transactional}), vérifier côté serveur
 * l'appartenance au tenant et le rôle de l'appelant, charger les entités via les repositories,
 * appeler leurs méthodes métier, enregistrer, puis publier les événements ({@code ApplicationEventPublisher}).
 * Renvoie des DTO, jamais une entité JPA, aux contrôleurs et aux autres modules.
 */
@Service
public class DocumentService {
    private final BookingService bookings;
    private final ShipmentService shipments;
    private final org.saas.logisphere.dispatch.service.DispatchService dispatch;
    private final org.saas.logisphere.document.infrastructure.repository.DocumentMetadataRepository metadata;
    private final org.saas.logisphere.document.infrastructure.repository.PickupProofRepository proofs;

    DocumentService(BookingService bookings, ShipmentService shipments,
            org.saas.logisphere.dispatch.service.DispatchService dispatch,
            org.saas.logisphere.document.infrastructure.repository.DocumentMetadataRepository metadata,
            org.saas.logisphere.document.infrastructure.repository.PickupProofRepository proofs) {
        this.bookings = bookings;
        this.shipments = shipments;
        this.dispatch = dispatch;
        this.metadata = metadata;
        this.proofs = proofs;
    }

    /** Génération déterministe en mémoire ; aucune écriture externe ni URL publique. */
    @Transactional
    public LabelDownload bookingLabel(UUID userId, UUID bookingId) {
        var booking = bookings.getForOrganization(userId, bookingId);
        if (!"CONFIRMED".equals(booking.status()) || booking.trackingNumber() == null) {
            throw new ConflictException("LABEL_UNAVAILABLE", "Étiquette indisponible");
        }
        var label = shipments.lockLabel(booking.tenantId(), booking.id(), booking.trackingNumber());
        byte[] pdf;
        try {
            pdf = ParcelLabelPdf.render(label.trackingNumber(), label.barcode());
        } catch (IllegalArgumentException invalidIdentifier) {
            // Un ancien identifiant incohérent ne doit ni être révélé ni faire avancer l'état.
            throw new ConflictException("LABEL_UNAVAILABLE", "Étiquette indisponible");
        }
        // Si le rendu lève une exception, la transition n'a jamais lieu.
        shipments.labelAvailable(booking.tenantId(), label.shipmentId());
        return new LabelDownload("etiquette-" + label.trackingNumber() + ".pdf", pdf);
    }

    @Transactional
    public org.saas.logisphere.document.dto.PickupProofView uploadPickupProof(UUID userId, UUID tenantId, UUID missionId,
            org.saas.logisphere.document.dto.PickupProofKind kind, byte[] bytes) {
        if (kind == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_SIGNATURE || kind == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_FAILURE_PHOTO)
            throw new org.saas.logisphere.shared.domain.DomainException("INVALID_PICKUP_PROOF", "Type incompatible");
        var ctx = dispatch.lockPickupExecution(userId, tenantId, missionId, false);
        if (proofs.countByTenantIdAndMissionIdAndAssignmentId(tenantId, missionId, ctx.assignmentId()) >= 10) {
            throw new org.saas.logisphere.shared.domain.DomainException("PICKUP_PROOF_LIMIT", "Limite de preuves atteinte");
        }
        var image = PickupProofImage.validate(bytes);
        var doc = org.saas.logisphere.document.infrastructure.entity.DocumentMetadata.startUpload(
                org.saas.logisphere.document.infrastructure.entity.DocumentOwnerType.PARCEL, ctx.parcelId(), tenantId,
                "pickup-private/" + org.saas.logisphere.shared.domain.Ids.newId(), "pickup-proof",
                image.contentType(), image.bytes().length);
        doc.completeUpload(sha256(image.bytes()), true);
        metadata.saveAndFlush(doc);
        proofs.save(new org.saas.logisphere.document.infrastructure.entity.PickupProof(doc.getId(), tenantId,
                missionId, ctx.assignmentId(), ctx.actorEmployeeId(), kind, image.bytes()));
        return new org.saas.logisphere.document.dto.PickupProofView(doc.getId(), kind, doc.getContentType(), doc.getSizeBytes());
    }

    @Transactional
    public org.saas.logisphere.document.dto.PickupProofView uploadDeliverySignature(UUID userId, UUID tenantId, UUID missionId, byte[] bytes) {
        return uploadDeliveryProof(userId, tenantId, missionId, bytes, org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_SIGNATURE);
    }

    @Transactional
    public org.saas.logisphere.document.dto.PickupProofView uploadDeliveryFailurePhoto(UUID userId, UUID tenantId, UUID missionId, byte[] bytes) {
        return uploadDeliveryProof(userId, tenantId, missionId, bytes, org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_FAILURE_PHOTO);
    }

    private org.saas.logisphere.document.dto.PickupProofView uploadDeliveryProof(UUID userId, UUID tenantId, UUID missionId, byte[] bytes,
            org.saas.logisphere.document.dto.PickupProofKind kind) {
        var ctx = dispatch.lockDeliveryExecution(userId, tenantId, missionId);
        if (ctx.departedAt() == null) throw new org.saas.logisphere.shared.domain.ConflictException("DELIVERY_NOT_DEPARTED", "Depart obligatoire");
        if (proofs.countByTenantIdAndMissionIdAndAssignmentId(tenantId, missionId, ctx.assignmentId()) >= 10)
            throw new org.saas.logisphere.shared.domain.DomainException("DELIVERY_PROOF_LIMIT", "Limite de preuves atteinte");
        var image = PickupProofImage.validate(bytes);
        var doc = org.saas.logisphere.document.infrastructure.entity.DocumentMetadata.startUpload(
                org.saas.logisphere.document.infrastructure.entity.DocumentOwnerType.PARCEL, ctx.parcelId(), tenantId,
                "delivery-private/" + org.saas.logisphere.shared.domain.Ids.newId(), kind.name().toLowerCase(java.util.Locale.ROOT), image.contentType(), image.bytes().length);
        doc.completeUpload(sha256(image.bytes()), true);
        metadata.saveAndFlush(doc);
        proofs.save(new org.saas.logisphere.document.infrastructure.entity.PickupProof(doc.getId(), tenantId,
                missionId, ctx.assignmentId(), ctx.actorEmployeeId(), kind, image.bytes()));
        return new org.saas.logisphere.document.dto.PickupProofView(doc.getId(), kind, doc.getContentType(), doc.getSizeBytes());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void requireDeliverySignature(org.saas.logisphere.dispatch.dto.DeliveryExecution ctx, UUID id) {
        var proof = deliverySignature(ctx, id);
        var doc = metadata.findByTenantIdAndId(ctx.tenantId(), id).orElseThrow();
        if (doc.getStatus() != org.saas.logisphere.document.infrastructure.entity.DocumentStatus.AVAILABLE
                || !ctx.parcelId().equals(doc.getOwnerId()) || !sha256(proof.getContent()).equals(doc.getSha256()))
            throw new org.saas.logisphere.shared.domain.DomainException("INVALID_DELIVERY_SIGNATURE", "Signature incompatible");
    }

    private org.saas.logisphere.document.infrastructure.entity.PickupProof deliverySignature(
            org.saas.logisphere.dispatch.dto.DeliveryExecution ctx, UUID id) {
        return proofs.findByIdAndTenantIdAndMissionIdAndAssignmentIdAndActorEmployeeId(
                id, ctx.tenantId(), ctx.missionId(), ctx.assignmentId(), ctx.actorEmployeeId())
                .filter(p -> p.getKind() == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_SIGNATURE)
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Signature introuvable"));
    }

    @Transactional
    public ProofDownload driverDeliverySignature(UUID userId, UUID tenantId, UUID missionId, UUID proofId) {
        return download(deliverySignature(dispatch.lockDeliveryExecution(userId, tenantId, missionId, true), proofId), tenantId);
    }

    @Transactional(readOnly = true)
    public ProofDownload dispatcherDeliverySignature(UUID userId, UUID tenantId, UUID missionId, UUID proofId) {
        dispatch.authorizeDeliveryProofReader(userId, tenantId, missionId);
        var proof = proofs.findByIdAndTenantIdAndMissionId(proofId, tenantId, missionId)
                .filter(p -> p.getKind() == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_SIGNATURE)
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Signature introuvable"));
        return download(proof, tenantId);
    }

    private org.saas.logisphere.document.infrastructure.entity.PickupProof deliveryFailurePhoto(
            org.saas.logisphere.dispatch.dto.DeliveryExecution ctx, UUID id) {
        return proofs.findByIdAndTenantIdAndMissionIdAndAssignmentIdAndActorEmployeeId(
                id, ctx.tenantId(), ctx.missionId(), ctx.assignmentId(), ctx.actorEmployeeId())
                .filter(p -> p.getKind() == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_FAILURE_PHOTO)
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Photo introuvable"));
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void requireDeliveryFailurePhoto(org.saas.logisphere.dispatch.dto.DeliveryExecution ctx, UUID id) {
        var proof = deliveryFailurePhoto(ctx, id);
        var doc = metadata.findByTenantIdAndId(ctx.tenantId(), id).orElseThrow();
        if (doc.getStatus() != org.saas.logisphere.document.infrastructure.entity.DocumentStatus.AVAILABLE
                || !ctx.parcelId().equals(doc.getOwnerId()) || !sha256(proof.getContent()).equals(doc.getSha256()))
            throw new org.saas.logisphere.shared.domain.DomainException("INVALID_DELIVERY_FAILURE_PHOTO", "Photo incompatible");
    }

    @Transactional
    public ProofDownload driverDeliveryFailurePhoto(UUID userId, UUID tenantId, UUID missionId, UUID proofId) {
        return download(deliveryFailurePhoto(dispatch.lockDeliveryExecution(userId, tenantId, missionId, true), proofId), tenantId);
    }

    @Transactional(readOnly = true)
    public ProofDownload dispatcherDeliveryFailurePhoto(UUID userId, UUID tenantId, UUID missionId, UUID proofId) {
        dispatch.authorizeDeliveryProofReader(userId, tenantId, missionId);
        var proof = proofs.findByIdAndTenantIdAndMissionId(proofId, tenantId, missionId)
                .filter(p -> p.getKind() == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_FAILURE_PHOTO)
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Photo introuvable"));
        return download(proof, tenantId);
    }

    /** Metadata only, and only for a recorded proof of the authorized mission and parcel. */
    @Transactional(readOnly = true)
    public java.util.Optional<org.saas.logisphere.document.dto.PickupProofView> historyProof(UUID userId,
            UUID tenantId, UUID missionId, UUID parcelId, UUID proofId,
            org.saas.logisphere.document.dto.PickupProofKind... allowedKinds) {
        if (missionId == null || parcelId == null || proofId == null) return java.util.Optional.empty();
        var kind = proofs.findKind(proofId, tenantId, missionId).orElse(null);
        if (kind == null || !java.util.Arrays.asList(allowedKinds).contains(kind)) return java.util.Optional.empty();
        if (kind == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_SIGNATURE
                || kind == org.saas.logisphere.document.dto.PickupProofKind.DELIVERY_FAILURE_PHOTO)
            dispatch.authorizeDeliveryProofReader(userId, tenantId, missionId);
        else dispatch.authorizePickupProofReader(userId, tenantId, missionId);
        return metadata.findByTenantIdAndId(tenantId, proofId)
                .filter(d -> d.getStatus() == org.saas.logisphere.document.infrastructure.entity.DocumentStatus.AVAILABLE
                        && d.getOwnerType() == org.saas.logisphere.document.infrastructure.entity.DocumentOwnerType.PARCEL
                        && parcelId.equals(d.getOwnerId()))
                .map(d -> new org.saas.logisphere.document.dto.PickupProofView(d.getId(), kind,
                        d.getContentType(), d.getSizeBytes()));
    }

    /** Confirmation may reference only a validated private file for its exact current assignment. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void requirePickupProof(org.saas.logisphere.dispatch.dto.PickupExecution ctx, UUID id,
            boolean damage) {
        if (id == null) throw new org.saas.logisphere.shared.domain.DomainException(
                damage ? "PICKUP_DAMAGE_PHOTO_REQUIRED" : "PICKUP_PROOF_REQUIRED", "Preuve obligatoire");
        var proof = proofs.findByIdAndTenantIdAndMissionIdAndAssignmentIdAndActorEmployeeId(
                id, ctx.tenantId(), ctx.missionId(), ctx.assignmentId(), ctx.actorEmployeeId())
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Preuve introuvable"));
        boolean kindMatches = damage
                ? proof.getKind() == org.saas.logisphere.document.dto.PickupProofKind.DAMAGE_PHOTO
                : proof.getKind() != org.saas.logisphere.document.dto.PickupProofKind.DAMAGE_PHOTO;
        var doc = metadata.findByTenantIdAndId(ctx.tenantId(), id).orElseThrow();
        if (!kindMatches || doc.getStatus() != org.saas.logisphere.document.infrastructure.entity.DocumentStatus.AVAILABLE
                || !ctx.parcelId().equals(doc.getOwnerId()) || !sha256(proof.getContent()).equals(doc.getSha256())) {
            throw new org.saas.logisphere.shared.domain.DomainException("INVALID_PICKUP_PROOF", "Preuve incompatible");
        }
    }

    @Transactional
    public ProofDownload driverPickupProof(UUID userId, UUID tenantId, UUID missionId, UUID proofId) {
        var ctx = dispatch.lockPickupExecution(userId, tenantId, missionId, false);
        var proof = proofs.findByIdAndTenantIdAndMissionIdAndAssignmentIdAndActorEmployeeId(
                proofId, tenantId, missionId, ctx.assignmentId(), ctx.actorEmployeeId())
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Preuve introuvable"));
        return download(proof, tenantId);
    }

    @Transactional(readOnly = true)
    public ProofDownload dispatcherPickupProof(UUID userId, UUID tenantId, UUID missionId, UUID proofId) {
        dispatch.authorizePickupProofReader(userId, tenantId, missionId);
        var proof = proofs.findByIdAndTenantIdAndMissionId(proofId, tenantId, missionId)
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Preuve introuvable"));
        return download(proof, tenantId);
    }

    private ProofDownload download(org.saas.logisphere.document.infrastructure.entity.PickupProof proof, UUID tenantId) {
        var doc = metadata.findByTenantIdAndId(tenantId, proof.getId())
                .filter(d -> d.getStatus() == org.saas.logisphere.document.infrastructure.entity.DocumentStatus.AVAILABLE)
                .orElseThrow(() -> new org.saas.logisphere.shared.domain.NotFoundException("Preuve introuvable"));
        return new ProofDownload(doc.getContentType(), proof.getContent());
    }

    private static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public record ProofDownload(String contentType, byte[] bytes) {}

    public record LabelDownload(String filename, byte[] pdf) {}
}
