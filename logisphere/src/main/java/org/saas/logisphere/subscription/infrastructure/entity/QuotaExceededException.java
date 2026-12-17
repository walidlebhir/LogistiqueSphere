package org.saas.logisphere.subscription.infrastructure.entity;


/** Quota atteint : l'action est bloquée côté serveur. */
public class QuotaExceededException extends org.saas.logisphere.shared.domain.QuotaExceededException {

    public QuotaExceededException(String metric, long limit) {
        super(metric, limit);
    }
}
