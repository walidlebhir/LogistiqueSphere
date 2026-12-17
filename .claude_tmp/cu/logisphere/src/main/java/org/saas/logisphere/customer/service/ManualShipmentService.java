package org.saas.logisphere.customer.service;

import org.saas.logisphere.customer.dto.AddressData;
import org.saas.logisphere.customer.dto.ManualShipmentRequest;
import org.saas.logisphere.customer.dto.ShipmentRequestView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Saisie d'une expédition unitaire (un seul colis) dans l'espace pro : crée la demande puis, si demandé,
 * enregistre le destinataire dans le carnet partagé — le tout dans UNE transaction (pas de demande créée
 * sans son destinataire si l'enregistrement échoue, et inversement).
 */
@Service
@Transactional
public class ManualShipmentService {

    private final ShipmentImportService imports;
    private final RecipientService recipients;

    ManualShipmentService(ShipmentImportService imports, RecipientService recipients) {
        this.imports = imports;
        this.recipients = recipients;
    }

    public ShipmentRequestView create(UUID userId, ManualShipmentRequest body) {
        ShipmentRequestView created = imports.createManual(userId, body);
        if (body.saveRecipient()) {
            recipients.saveIfAbsent(userId, new AddressData(null, body.recipientName(), body.recipientPhone(),
                    body.addressLine1(), null, body.city(), null, body.postalCode(), body.countryCode(), null, null));
        }
        return created;
    }
}
