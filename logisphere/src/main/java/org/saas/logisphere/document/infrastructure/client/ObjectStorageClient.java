package org.saas.logisphere.document.infrastructure.client;

import org.springframework.stereotype.Component;

/**
 * Client du stockage objet privé (S3/MinIO) : URL de téléversement et de téléchargement temporaires, suppression.
 * <p>
 * Utilisé par le service du module document. URL et identifiants viennent de la
 * configuration (variables d'environnement), jamais du code. Les tests utilisent un double,
 * jamais le vrai service.
 */
@Component
class ObjectStorageClient {
}
