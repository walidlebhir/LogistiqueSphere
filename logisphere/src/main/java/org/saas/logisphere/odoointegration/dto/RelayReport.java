package org.saas.logisphere.odoointegration.dto;

/** Bilan d'un passage du relais : envoyés, en échec (réessayés plus tard), passés DEAD. */
public record RelayReport(int sent, int failed, int dead) {

    public static RelayReport empty() {
        return new RelayReport(0, 0, 0);
    }

    public int total() {
        return sent + failed + dead;
    }
}
