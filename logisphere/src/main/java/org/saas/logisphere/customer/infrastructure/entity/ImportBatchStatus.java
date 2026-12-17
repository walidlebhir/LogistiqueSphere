package org.saas.logisphere.customer.infrastructure.entity;

/** Résultat de la validation d'un lot importé. */
public enum ImportBatchStatus {
    /** Toutes les lignes sont valides (nouvelles ou déjà importées). */
    VALIDATED,
    /** Une partie des lignes est en erreur : les lignes valides sont créées, les autres listées dans le rapport. */
    PARTIALLY_VALIDATED,
    /** Aucune ligne valide. */
    REJECTED
}
