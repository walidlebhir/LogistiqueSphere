package org.saas.logisphere.dispatch.dto;

/** Type de mission : collecte, transfert (agence → hub → hub), livraison, retour. */
public enum MissionType {
    PICKUP,
    TRANSFER,
    DELIVERY,
    RETURN
}
