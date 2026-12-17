/**
 * Noyau partagé (shared kernel) : types techniques et valeurs métier communes
 * (identifiants, cycle de vie, montants, codes ISO). Ne contient aucune entité persistée
 * ni aucune logique propre à un module métier.
 */
@ApplicationModule(displayName = "Shared kernel", type = ApplicationModule.Type.OPEN)
package org.saas.logisphere.shared;

import org.springframework.modulith.ApplicationModule;
