# LogiFlow

Plateforme logistique reliant les clients, les transporteurs et leurs équipes d'exploitation, depuis la réservation jusqu'au suivi de la livraison.

## Language

### Réservation et transport

**Réservation**:
Engagement d'un client auprès d'un transporteur pour un service de transport. Une réservation confirmée donne lieu à une ou plusieurs **Expéditions**.

**Expédition**:
Envoi physique issu d'une **Réservation**, identifié par un numéro de suivi et composé d'un ou plusieurs **Colis** et de **Segments de transport**.

**Colis**:
Unité physique identifiable d'une **Expédition**, prise en charge et suivie individuellement.

**Segment de transport**:
Partie ordonnée du trajet d'une **Expédition** entre deux points, sous la responsabilité d'un opérateur de transport.

**Mission**:
Travail terrain planifié par le dispatcher pour exécuter une opération sur des **Colis** : collecte, transfert, livraison ou retour.

**Collecte**:
Prise en charge physique d'un **Colis** auprès de son expéditeur, constatée par un scan.

**Transit**:
Phase de déplacement d'un **Colis** entre sa **Collecte** et sa mise en livraison.

**Livraison**:
Remise physique d'un **Colis** à son destinataire, attestée par une **Preuve de livraison**.

**Preuve de livraison**:
Justificatif attestant la remise d'un **Colis** au destinataire conformément aux règles du service de transport.

### Planification des opérations

**Agence responsable**:
Agence du transporteur chargée de l'organisation des missions d'une **Expédition**.

**Expédition non affectée**:
**Expédition** qui n'est pas encore rattachée à une **Agence responsable**.

**Dispatcher**:
Collaborateur du transporteur chargé de transformer les **Expéditions** en travail terrain et de piloter leurs **Missions** ; son périmètre peut être global ou limité à une agence.

**Collecte à planifier**:
Prise en charge d'un **Colis** qui n'a pas encore été collecté et ne dispose d'aucune **Mission** de collecte active.

**Mission active**:
**Mission** planifiée, affectée ou en cours, qui n'est ni terminée, ni échouée, ni annulée.

**Affectation**:
Attribution d'un chauffeur et d'un véhicule à une **Mission**.

**Affectation acceptée**:
**Affectation** confirmée par le chauffeur, qui devient responsable de l'exécution de la **Mission**.

### Suivi et livraison

**Tentative de livraison**:
Exécution d'une **Mission** de livraison auprès du destinataire, aboutissant à une **Livraison** ou à un échec motivé.

**Événement de suivi**:
Fait horodaté de l'exécution d'une **Expédition**, associé à une opération ou à un changement d'état observé.

**Lien de suivi invité**:
Accès sécurisé permettant au destinataire sans compte de consulter les **Événements de suivi** autorisés pour une seule **Expédition**.
