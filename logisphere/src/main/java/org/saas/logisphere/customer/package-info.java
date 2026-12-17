/**
 * Clients marketplace (particuliers et professionnels), organisations B2B et carnet d'adresses.
 * <p>
 * Espace client professionnel (spec 03) : organisation et membres OWNER/MEMBER, carnet de destinataires,
 * import CSV et API d'expéditions (demandes en attente de réservation), clés d'API, tableau de bord et COD.
 * Dépend de {@code carrier} pour vérifier qu'un transporteur imposé à un lot est publié.
 */
@ApplicationModule(
        displayName = "Customer",
        allowedDependencies = {"shared", "identity::service", "identity::dto", "carrier::service", "carrier::dto"})
package org.saas.logisphere.customer;

import org.springframework.modulith.ApplicationModule;
