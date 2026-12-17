package org.saas.logisphere.shared.domain;

/**
 * Quota de l'abonnement atteint (RG-TR-50) : la création est refusée côté serveur.
 * Traduit en HTTP 403 avec le code {@code QUOTA_EXCEEDED} et la métrique concernée.
 */
public class QuotaExceededException extends ForbiddenOperationException {

    private final String metric;
    private final long limit;

    public QuotaExceededException(String metric, long limit) {
        super("QUOTA_EXCEEDED", "Quota " + metric + " atteint (limite " + limit + "). Demandez un changement d'offre.");
        this.metric = metric;
        this.limit = limit;
    }

    public String getMetric() {
        return metric;
    }

    public long getLimit() {
        return limit;
    }
}
