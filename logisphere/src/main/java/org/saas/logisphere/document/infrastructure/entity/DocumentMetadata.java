package org.saas.logisphere.document.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.saas.logisphere.shared.domain.AuditableEntity;
import org.saas.logisphere.shared.domain.BaseEntity;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.Ids;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Métadonnées d'un fichier en stockage objet privé (le contenu n'est jamais en base).
 * Le téléchargement passe par un lien temporaire après contrôle d'accès sur le propriétaire.
 */
@Entity
@Table(name = "document_metadata", schema = "document")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentMetadata extends AuditableEntity {

    private static final long MAX_SIZE_BYTES = 25L * 1024 * 1024;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 30, updatable = false)
    private DocumentOwnerType ownerType;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Column(name = "storage_key", nullable = false, unique = true, length = 300, updatable = false)
    private String storageKey;

    @Column(name = "file_name", length = 255, updatable = false)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 100, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "sha256", length = 64)
    private String sha256;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private DocumentStatus status;

    private DocumentMetadata(DocumentOwnerType ownerType, UUID ownerId, UUID tenantId, String storageKey,
                             String fileName, String contentType, long sizeBytes) {
        super(Ids.newId());
        if (sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
            throw new DomainException("Taille de fichier refusée : " + sizeBytes);
        }
        this.ownerType = Objects.requireNonNull(ownerType, "ownerType");
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        this.tenantId = tenantId;
        this.storageKey = Objects.requireNonNull(storageKey, "storageKey");
        this.fileName = fileName;
        this.contentType = Objects.requireNonNull(contentType, "contentType");
        this.sizeBytes = sizeBytes;
        this.status = DocumentStatus.UPLOADING;
    }

    public static DocumentMetadata startUpload(DocumentOwnerType ownerType, UUID ownerId, UUID tenantId,
                                               String storageKey, String fileName, String contentType, long sizeBytes) {
        return new DocumentMetadata(ownerType, ownerId, tenantId, storageKey, fileName, contentType, sizeBytes);
    }

    /** Fichier reçu et analysé : disponible, ou mis en quarantaine si l'analyse échoue. */
    public void completeUpload(String sha256, boolean scanClean) {
        if (status != DocumentStatus.UPLOADING) {
            throw new DomainException("Téléversement déjà finalisé");
        }
        this.sha256 = Objects.requireNonNull(sha256, "sha256");
        this.status = scanClean ? DocumentStatus.AVAILABLE : DocumentStatus.QUARANTINED;
    }

    public void delete() {
        this.status = DocumentStatus.DELETED;
    }
}
