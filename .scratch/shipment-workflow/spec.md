# LogiFlow — Parcours national direct des expéditions

**Status:** ready-for-agent  
**Date de rédaction:** 2026-12-26  
**Périmètre:** premier incrément Software Factory — Business, Driver web et Marketplace.  
**Validation:** dix décisions métier et frontières de test validées pendant le grilling. La présente synthèse et les tickets doivent être approuvés explicitement avant tout développement. Le label n'autorise pas à commencer avant ces approbations.

## Problem Statement

Après confirmation d'une réservation, LogiFlow crée déjà une expédition et un colis. Le dispatcher sait créer et affecter des missions et le chauffeur sait accepter, démarrer et terminer une mission. Cependant, le travail à planifier correspond aujourd'hui principalement à des missions déjà créées ; une expédition confirmée n'est pas reliée de bout en bout à ses missions et scans. Le tracking et les preuves de collecte/livraison ne sont pas encore opérationnels.

Le transporteur doit traiter une expédition réelle depuis sa réservation confirmée jusqu'à sa livraison prouvée, à travers un parcours contrôlé plutôt que des changements de statut déclaratifs. Le client et le destinataire doivent pouvoir en suivre l'avancement, sans exposition des données privées. Le premier incrément doit être étroit, démontrable et compatible avec les fonctions existantes.

## Solution

Mettre en place un parcours national routier direct pour une expédition STANDARD ou EXPRESS composée d'un seul colis, avec collecte à domicile, sans transfert par hub. L'agence responsable est sélectionnée manuellement. Le dispatcher planifie la collecte et, après collecte effective, la livraison avec le même chauffeur et le même véhicule. Le chauffeur accepte les affectations et chaque étape terrain est constatée par des événements et des preuves. La prise en charge, le transit, la livraison, l'échec motivé et la nouvelle tentative sont reflétés dans un suivi cohérent.

L'incrément exploite les interfaces Business, Driver web connecté et Marketplace existantes ; il ne crée pas une seconde application métier. Il respecte le vocabulaire partagé et les règles de transport, d'isolation, de sécurité, de confidentialité et de fiabilité de LogiFlow.

## User Stories

1. En tant que client expéditeur, je veux que ma réservation confirmée donne lieu à une expédition et un colis, afin de suivre le transport.
2. En tant que client expéditeur, je veux une étiquette PDF par colis contenant QR code, code-barres et numéro de suivi, afin d'identifier mon colis.
3. En tant que dispatcher global ou administrateur, je veux voir les expéditions non affectées, afin de choisir leur agence responsable.
4. En tant que dispatcher global ou administrateur, je veux rattacher manuellement une expédition admissible à une agence active de mon transporteur, afin de désigner l'équipe responsable.
5. En tant que dispatcher d'agence, je veux voir seulement les expéditions de mon périmètre, afin de respecter la confidentialité.
6. En tant que dispatcher, je veux voir les collectes à planifier, y compris les expéditions CREATED et READY_FOR_PICKUP admissibles, afin de ne pas oublier de colis confirmés.
7. En tant que dispatcher, je veux filtrer ce travail par date, agence, zone, offre et état, afin de traiter les demandes urgentes en priorité.
8. En tant que dispatcher, je veux connaître le colis attendu et les informations nécessaires à la mission, afin de préparer une collecte correcte.
9. En tant que dispatcher, je veux planifier une mission PICKUP liée au segment et au colis, afin de transformer l'expédition en travail terrain.
10. En tant que dispatcher, je veux que la collecte planifiée quitte la file, afin d'éviter les doublons.
11. En tant que dispatcher, je veux qu'une collecte annulée ou échouée réapparaisse si le colis n'a pas été collecté, afin de la replanifier.
12. En tant que dispatcher, je veux choisir un chauffeur et un véhicule autorisés et disponibles, afin de préparer une affectation réalisable.
13. En tant que dispatcher, je veux que le système contrôle le permis, les documents, la compatibilité, les capacités applicables et les conflits de planning, afin de refuser les affectations invalides.
14. En tant que chauffeur, je veux recevoir une proposition de mission, afin de l'accepter ou de la refuser.
15. En tant que chauffeur, je veux refuser une mission avec motif, afin que le dispatcher puisse la réaffecter.
16. En tant que dispatcher, je veux consulter et réaffecter une mission refusée, afin que le travail ne soit pas perdu.
17. En tant que chauffeur, je veux démarrer uniquement une mission acceptée durant mon service, afin de sécuriser son exécution.
18. En tant que chauffeur, je veux scanner le code du colis et vérifier son appartenance à ma mission, afin d'éviter une prise en charge erronée.
19. En tant que chauffeur, je veux déclarer l'état du colis et joindre une photo en cas de dommage, afin de signaler les anomalies.
20. En tant que chauffeur, je veux confirmer la collecte avec une signature ou une photo de récupération, afin de prouver le transfert de garde.
21. En tant que chauffeur, je veux obtenir le même résultat si je retransmets un scan réussi, afin d'éviter les doublons.
22. En tant que chauffeur, je veux signaler un expéditeur absent ou un échec de collecte avec motif, afin que le dispatcher puisse replanifier.
23. En tant que dispatcher, je veux voir qu'une collecte valide est terminée, afin de programmer la suite du transport.
24. En tant que dispatcher, je veux planifier manuellement une mission DELIVERY après collecte, sur le même segment avec le même chauffeur et véhicule, afin de préserver la chaîne de garde sans hub.
25. En tant que chauffeur, je veux accepter ma mission de livraison et enregistrer le chargement, afin que le colis passe en transit.
26. En tant que chauffeur, je veux confirmer le départ en livraison, afin que OUT_FOR_DELIVERY reflète la réalité du terrain.
27. En tant que destinataire, je veux être informé lors du départ en livraison, afin de me préparer.
28. En tant que chauffeur, je veux scanner le colis à la remise, saisir le nom du réceptionnaire et capturer sa signature, afin de produire une preuve horodatée et géolocalisée.
29. En tant que transporteur, je veux empêcher une livraison réussie sans preuve valide, afin de protéger la chaîne de garde.
30. En tant que dispatcher, je veux que la mission et le segment soient terminés quand la livraison est prouvée, afin de connaître le travail restant.
31. En tant que chauffeur, je veux signaler un échec de livraison avec motif normalisé et preuves exigées, afin de ne pas déclarer une livraison fictive.
32. En tant que dispatcher, je veux consulter la file des échecs, motifs, preuves et tentatives antérieures, afin de décider d'une nouvelle tentative.
33. En tant que dispatcher, je veux reprogrammer manuellement une livraison échouée tant que la limite n'est pas atteinte, afin de donner une nouvelle chance au colis.
34. En tant que dispatcher, je veux connaître le dépassement de la limite et empêcher un nouvel essai standard, afin de traiter le dossier.
35. En tant que client authentifié, je veux voir l'historique des expéditions dont j'ai la responsabilité, afin de connaître leur avancement.
36. En tant que destinataire invité, je veux un lien sécurisé avec événements autorisés, ETA et transporteur, afin de suivre mon colis sans compte.
37. En tant que destinataire invité, je veux consulter la date, l'heure et la méthode de preuve après livraison sans obtenir l'image complète de la signature, afin de préserver la confidentialité.
38. En tant que visiteur, je veux obtenir uniquement le statut, la dernière ville et l'ETA par numéro de suivi, afin de suivre un envoi sans accès aux données privées.
39. En tant que destinataire, je veux que le lien expire au délai validé et soit révocable, afin que le suivi invité ne reste pas ouvert indéfiniment.
40. En tant que dispatcher, je veux consulter les événements, missions, affectations et preuves de mon périmètre, afin de superviser l'expédition.
41. En tant que transporteur, je veux que les scans rejoués restent idempotents et les états finaux irréversibles, afin de conserver un historique fiable.
42. En tant qu'utilisateur, je veux que mes données ne soient pas accessibles à un autre transporteur ni à un acteur hors périmètre, afin de protéger la confidentialité.
43. En tant qu'utilisateur, je veux des écrans et messages en français, arabe et anglais sur les interfaces existantes, afin de travailler dans ma langue.

## Implementation Decisions

### 1. Offre admissible et création

- National direct, routier, collecte à domicile, un colis, service STANDARD ou EXPRESS autorisant signature + nom, sans COD ni exigence OTP/proof alternative. Une offre exclue ne peut contourner ses règles.
- Réutiliser la création existante au traitement de BookingConfirmed et le numéro de suivi unique ; ne pas recréer la réservation, le devis, le paiement ou la facturation. Un rejeu ne crée pas d'expédition ou colis supplémentaire. Conserver les informations confirmées nécessaires (mode de remise, créneau, offre/priorité, origine/destination, colis, ETA si connue) via les interfaces publiques de booking. Ne pas supposer une collecte domicile lorsque les données historiques sont insuffisantes.
- Étiquette PDF par colis, avec identifiant unique stable. CREATED → READY_FOR_PICKUP quand l'étiquette est disponible (RG-TR §3.2). Les deux états sont visibles à planifier, mais la collecte effective exige READY_FOR_PICKUP.

### 2. Agence, planning et affectation (US-DSP-01/02/04/05/10)

- Une expédition non affectée relève du transporteur propriétaire et n'est visible avant rattachement que par un ADMIN ou DISPATCHER à périmètre global autorisé. Rattachement manuel à une agence active du même transporteur. Le dispatcher d'agence ne voit et ne traite que son périmètre.
- File paginée des expéditions admissibles CREATED/READY_FOR_PICKUP sans mission PICKUP active, séparée de la liste des missions existantes. Filtres date, agence (y compris non affectée), zone (ville de collecte), offre (nom confirmé) et état, cumulables avant pagination. Les dates s'entendent au jour de début du créneau dans le fuseau du tenant, ou à la date de création de l'expédition sans créneau. EXPRESS admissible en tête, puis date de création et identifiant. Fournir les données minimales de planification.
- Décision complémentaire validée pour le ticket 02 : EXPRESS est admis dans le même parcours que STANDARD, sans assouplir les règles nationales, routières, domicile, mono-colis, signature, sans COD/OTP.
- À la planification, créer/réutiliser le segment direct de l'expédition, opérateur = transporteur propriétaire, mode routier, entre les adresses expéditeur/destinataire. Mission PICKUP liée au segment et au colis avec date et éventuel créneau. Contrôler l'appartenance des références au tenant et à l'agence.
- Une mission active (PLANNED, ASSIGNED, IN_PROGRESS) bloque une seconde mission active du même type pour le colis, même sous concurrence. Annulation/échec de collecte libère la file si le colis n'a pas été collecté. Une collecte déjà réalisée ne revient jamais dans la file. Conserver l'historique des affectations.
- Réutiliser l'affectation manuelle existante, ses contrôles de disponibilité, permis, véhicule, compétences et conflits de planning ; respecter les contraintes de capacité applicables au colis. Ce parcours impose l'acceptation du chauffeur, sans contournement par l'option d'affectation directe. Refus avec motif → réaffectation. Une proposition est distincte d'une mission acceptée ; données personnelles nécessaires à l'exécution masquées hors mission active.

### 3. Exécution de la collecte, transit et livraison (US-DRV-03/05/06/08)

- Mission démarrable uniquement par le chauffeur qui possède son affectation ACCEPTED et qui est en service. Collecte : scan QR/code-barres du colis attendu, contrôle d'état, preuve de récupération signature ou photo. Dommage : photo obligatoire ; expéditeur ou colis absent : échec motivé, pas de collecte fictive.
- Confirmation valide : événement SCAN_PICKUP, colis puis expédition PICKED_UP, segment démarré si nécessaire, mission PICKUP COMPLETED. L'action générique de fin de mission ne doit pas permettre de contourner scan/preuve pour une mission liée au parcours. Préserver les usages existants de missions autonomes justifiés.
- Après collecte, dispatcher planifie manuellement DELIVERY sur le même segment et le même colis, avec le même chauffeur/véhicule pour le chemin direct nominal. Acceptation obligatoire. Scan de chargement SCAN_LOAD → IN_TRANSIT ; départ en livraison → OUT_FOR_DELIVERY et notification au destinataire. Aucun saut silencieux de PICKED_UP à OUT_FOR_DELIVERY pour ce parcours.
- Remise : scan, nom du réceptionnaire et signature, heure et position GPS de preuve. POD associée à l'expédition et au colis, accès privé, une seule preuve réussie. Proposition à approuver avec la spec : RG-DRV-04 mentionne 500 m ; appliquer ce seuil si l'adresse est géocodée de façon fiable, demander une justification si la distance est supérieure ou la mesure indisponible, sans inventer de coordonnées. Pas de GPS en direct.
- POD valide → colis et expédition DELIVERED, segment et mission DELIVERY COMPLETED. L'état de l'expédition est l'agrégat des colis (RG-TR-22) ; garder la capacité d'extension mais pas de parcours multi-colis dans cet incrément.
- Transitions nominales : CREATED → READY_FOR_PICKUP → PICKED_UP → IN_TRANSIT → OUT_FOR_DELIVERY → DELIVERED. Alternative OUT_FOR_DELIVERY → DELIVERY_FAILED → OUT_FOR_DELIVERY à la tentative suivante. Machines existantes : mission PLANNED → ASSIGNED → IN_PROGRESS → COMPLETED ou FAILED/CANCELLED ; affectation PROPOSED → ACCEPTED/DECLINED puis éventuellement REVOKED ; segment démarré au premier scan et terminé après remise. États finaux sans régression ; pas de modification générique de statut.

### 4. Échec et nouvelle tentative (US-DRV-09, US-DSP-08)

- Motifs : ABSENT, WRONG_ADDRESS, REFUSED, ACCESS_DENIED, DAMAGED, OTHER. Photo obligatoire pour ABSENT. Preuves/commentaires privés. Mission FAILED, expédition DELIVERY_FAILED, événement et alerte dispatcher ; pas de POD réussie.
- Nouvelle tentative = nouvelle mission datée, liée au même segment/colis et affectée manuellement. OUT_FOR_DELIVERY seulement au départ confirmé de la tentative. Limite configurable selon offre, sinon 3 tentatives au total (première comprise), comptant les tentatives réellement exécutées et non les brouillons, annulations ou doublons. Une seule mission DELIVERY active par colis.
- À la limite, bloquer un nouvel essai standard et signaler la décision nécessaire au dispatcher ; pas de retour expéditeur/relais automatique. Conserver l'historique et la dernière garde connue ; le traitement de stock/hub et les transferts ultérieurs ne sont pas déduits automatiquement d'un échec.

### 5. Événements, tracking et confidentialité (US-VIS-05, US-DST-01/05, US-CLI-12, US-DSP-07)

- Journal append-only des faits métier, avec références expédition/colis/segment/mission pertinentes, type, acteur/source, occurred_at et received_at en UTC et clé d'idempotence. Trier par occurred_at. Événement tardif autorisé après état final : conserver dans l'historique sans régression (RG-TR-20/21).
- Effet métier et événement cohérents. Même clé + auteur/périmètre/contenu → résultat initial sans doublon ; même clé et contenu différent → 422. Autorisation vérifiée avant divulgation de tout résultat.
- Visiteur par numéro : uniquement statut courant, dernière ville, ETA si connue. Pas de nom, téléphone, adresse, GPS, preuve ni données internes. Débit limité (proposition de US-VIS-05 : 20 recherches/min/IP configurable, 429 + Retry-After). Ni ville ni ETA inventées.
- Client authentifié : historique de transport des seules expéditions autorisées, propriété de réservation/périmètre organisationnel existant. Dispatcher : historique opérationnel et preuves autorisés selon tenant/agence. Destinataire invité : événements filtrés, ETA, transporteur ; après livraison, date/heure/méthode de preuve, jamais signature brute, prix, paiement, autres expéditions ni GPS temps réel.
- Lien invité unique, imprévisible (au moins 128 bits), révocable par expéditeur et délivré par canal transactionnel adapté ; expiration 30 jours après livraison dans le parcours (règle générale à partir de l'état final). Aucun token dans les logs ; vérifier expiration/révocation côté serveur.
- Notifications transactionnelles de collecte, départ en livraison et livraison, alerte dispatcher en cas d'échec. Réutiliser les capacités de notification/déduplication existantes, sans envoi réseau dans les tests.

### 6. Architecture, données et robustesse

- Préserver Spring Boot/Spring Modulith, Java 21, PostgreSQL et un schéma par module. Modules principaux : booking pour informations confirmées, shipment (expédition, colis, segment, POD), dispatch (missions, liens colis, affectations, périmètre), tracking (journal et lectures), ainsi que tenant, carrier, driver, fleet, customer, document, notification et audit via interfaces publiques. Pas d'accès aux repositories ou entités internes d'autres modules ; pas de cycle. DTO/records en sortie ; contrôleur → service → repository → entité.
- Shipment reste propriétaire des états de transport et de l'agence responsable ; dispatch reste propriétaire des missions/affectations ; tracking reste propriétaire du journal. Proposition technique : traiter les commandes de scan à une frontière applicative de tracking, appelant les services publics dispatch et shipment, sans dépendance inverse. Les commandes de planification continuent à utiliser dispatch. Les changements du graphe doivent rester sans cycle.
- Réutiliser expédition, colis, segment, mission, mission_parcel, affectation, tracking_event et proof_of_delivery. Compléter les informations et contraintes manquantes (agence, identification/étiquette, preuve de collecte, tentatives, validité/révocation du lien, invariants). Les mécanismes exacts sont précisés par ticket. Nouvelle migration Flyway pour tout changement de schéma, compatible avec les données existantes ; alignement entités/CHECK SQL ; jamais modifier une migration appliquée.
- Contrôler tenant, rôle, agence ou propriété, et affectation du chauffeur côté serveur. Tenant dans le chemin, jamais dans le corps. Filtrer repositories des données privées, contrôler toute référence croisée via services, DTO distincts selon public. 401 sans session, 403 membre sans rôle, 404 hors tenant/périmètre sans en révéler l'existence. Le projet documente que RLS PostgreSQL n'est pas encore actif : isolation applicative et tests obligatoires dès le premier ticket ; RLS pour données privées reste une exigence avant mise en production, limite explicite tant que non réalisée. Ne pas annoncer une isolation RLS inexistante.
- Transactions dans les services, version optimiste sur les agrégats concurrents, 409 avec rechargement, invariants concurrents protégés à la base ou par verrou approprié. Documents privés (étiquettes, signatures, photos, POD) via module document, propriétaire vérifié, références validées et liens signés temporaires ; pas d'URL arbitraire traitée comme preuve. Aucun appel S3/réseau dans la transaction métier ; coordonner téléversement privé validé et confirmation. Détail de l'adaptateur de stockage à confirmer au ticket si le support existant est incomplet.
- Événements après commit via Spring Modulith et écouteurs idempotents ; traiter la limite connue (absence de registre durable) avant de dépendre d'un événement asynchrone pour un invariant critique. Notifications et intégrations sortantes nécessitant envoi fiable via outbox, déduplication, retries et corrélation ; aucun accès direct à la base Odoo, ne pas bloquer les opérations en cours sur son indisponibilité. Audit sans secrets ni PII superflues.
- Appliquer les skills techniques Spring module, API contract, machine d'états, transactions/concurrence, isolation multi-tenant, Flyway, outbox/inbox, tests backend, UI feature, API client et i18n-RTL. Conserver les versions/conventions de la stack existante.

### 7. Contrat d'API et interfaces

Contrat fonctionnel proposé ; les chemins exacts sont contract-first par ticket, alignés sur les endpoints existants sans rupture de v1.

| Opération | Méthode | Accès | Entrée / sortie métier |
|---|---|---|---|
| File collectes à planifier | GET | ADMIN, DISPATCHER autorisés | Filtres, page → résumé expédition/colis, agence, état |
| Rattacher agence | POST action | ADMIN, DISPATCHER global | Agence active + version → expédition rattachée |
| Planifier/annuler collecte ou livraison | POST action | ADMIN, DISPATCHER autorisés | Date/créneau, expédition/colis/segment, version ou motif → mission |
| Affecter/réaffecter | POST action existante | Dispatcher/admin autorisé | Chauffeur, véhicule, version → proposition |
| Accepter/refuser/démarrer | POST actions existantes | Chauffeur affecté | Acceptation/refus/démarrage → état de mission |
| Confirmer collecte, chargement, départ, échec | POST actions | Chauffeur accepté, mission appropriée | Scan, heure, preuve/motif selon action, Idempotency-Key → état |
| Confirmer livraison | POST action | Chauffeur accepté | Scan, réceptionnaire, signature privée, position/justification, temps, Idempotency-Key → POD |
| File échecs et nouvelle tentative | GET / POST action | Dispatcher/admin autorisé | Motif, tentative, preuve autorisée, date/créneau → mission ou conflit de limite |
| Historique opérationnel | GET | Dispatcher/admin autorisé | Expédition → événements, missions, preuves filtrés |
| Historique client | GET | Client propriétaire autorisé | Expédition → état et événements |
| Suivi public par numéro | GET | Public avec limitation | Numéro de suivi → statut, ville, ETA |
| Suivi invité et révocation | GET / POST action de révocation | Jeton destinataire ; expéditeur autorisé pour révocation | Jeton ou identifiant autorisé → événements filtrés/révocation |
| Étiquette/preuves autorisées | GET | Acteur autorisé selon objet | Identifiant → lien temporaire ou contenu contrôlé |

- DTO validés, erreurs ProblemDetail + code stable, 400 validation, 409 conflit/version/transition, 422 garde ou clé réutilisée avec autre contenu, 429 débit. Collections paginées et bornées. Régénérer OpenAPI, aligner le client et traduire les codes d'erreur.
- Business : file à planifier distincte des missions, allocation agence, planification, détail, affectation, échecs et historique. Driver web existant : acceptation/refus, démarrage, scans et preuves, progression et erreurs ; connecté seulement. Marketplace : étiquette autorisée, suivi client, public et invité.
- Réutiliser routes, composants, client HTTP et cache ; préserver fonctions existantes. Chaque vue gère chargement/vide/erreur/données ; gardes client pour ergonomie sans remplacer la sécurité serveur, cache invalidé au changement de transporteur, formulaire validé, clé idempotente réutilisable, français/arabe/anglais, RTL, responsive, dates au fuseau utilisateur.

### 8. Écarts existants

- La file actuelle compte essentiellement des missions PLANNED plutôt que les collectes confirmées sans mission. Corriger sans supprimer cette liste de missions.
- La création d'expédition confirmée est déjà implémentée ; un colis CREATED, pas de segment ni étiquette opérationnelle. Le plan de réservation transmis ne contient pas tous les champs nécessaires au parcours.
- Le modèle de mission accepte segment/colis mais la création de mission autonome ne les relie ou ne les valide pas suffisamment. Compléter les contrôles sans casser les usages existants.
- La complétion actuelle peut précéder scan/POD et tracking est essentiellement un squelette. Gardes requises pour les missions liées à ce parcours.
- Le code autorise PICKED_UP → OUT_FOR_DELIVERY ; ce parcours exige IN_TRANSIT. Aligner les règles touchées sans refonte globale injustifiée ; signaler tout autre conflit.
- RLS, registre durable de publication et capacité ne doivent pas être présentés comme résolus. Vérifier ces préconditions pour chaque ticket. La production reste conditionnée aux exigences transverses non satisfaites.

## Testing Decisions

- Frontières approuvées : API REST publique principale (MockMvc + Spring Boot + Testcontainers PostgreSQL), méthodes métier publiques des agrégats (JUnit 5/AssertJ), ArchitectureTest, interfaces existantes (build, lint, i18n et parcours fonctionnel manuel). Pas de nouveau framework frontend de test à ce stade.
- TDD en tranches verticales : un test observable RED puis implémentation minimale GREEN ; améliorer la structure pendant la revue. Ne pas tester les détails internes ni écrire tous les tests d'une couche avant implémentation. Favoriser l'interface publique la plus haute ; doubles de test uniquement aux frontières externes avec contrat fidèle ; Clock fixe.
- Précédents : BookingTest, ShipmentTest, MissionTest, TransporterOperationsIntegrationTests, ArchitectureTest et suites Testcontainers existantes. Migrations réelles, données indépendantes, pas d'ordre imposé ni réseau externe.
- Critères d'acceptation minimum (identifier les règles RG/US dans les tests) :
  - Étant donné une réservation confirmée admissible, quand BookingConfirmed est livré puis rejoué, alors une seule expédition et un colis existent au numéro de suivi et l'étiquette stable est disponible. Une réservation non confirmée ou offre exclue n'entre pas dans le parcours.
  - Étant donné deux transporteurs et deux agences, quand un acteur demande la file ou une ressource hors périmètre, alors aucune donnée hors périmètre n'est divulguée ; référence croisée = 404, mauvaise habilitation du membre = 403, non authentifié = 401.
  - Étant donné une expédition non affectée, quand le dispatcher global choisit une agence active de son tenant, alors seuls les acteurs autorisés du périmètre la traitent. Agence étrangère refusée.
  - Étant donné une collecte à planifier, quand deux planifications concurrentes portent sur le même colis, alors une seule mission active est créée. Annulation/collecte échouée non réalisée réintègre la file. Collecte réussie n'y retourne pas.
  - Étant donné une mission proposée ou refusée, quand un chauffeur tente de démarrer/scanner, alors action refusée ; affectation acceptée valide permet l'exécution. Conflits d'affectation, permis et véhicule non valides restent bloquants.
  - Étant donné une collecte acceptée et démarrée, quand un mauvais colis est scanné ou preuve manquante, alors aucun changement réussi. Scan et preuve valides terminent la collecte, démarrent le segment, mettent à jour colis/expédition et produisent un événement unique.
  - Étant donné un colis collecté, quand la livraison directe est planifiée/acceptée puis chargement/départ confirmés, alors IN_TRANSIT puis OUT_FOR_DELIVERY sont observables dans le bon ordre ; saut/interversion non autorisé refusé.
  - Étant donné une livraison en cours, quand POD complète et autorisée confirmée, alors colis/expédition DELIVERED, segment/mission COMPLETED et preuve unique accessible aux seuls acteurs permis. Signature absente, identifiant faux ou preuve non autorisée refusés.
  - Étant donné une livraison impossible, quand motif avec preuve exigée est fourni, alors DELIVERY_FAILED/mission FAILED et alerte ; une tentative autorisée peut être planifiée, quatrième tentative au plafond par défaut bloquée.
  - Étant donné un événement déjà traité, quand même clé/contenu est rejoué, alors effet unique ; autre contenu = 422 ; événement tardif final journalisé sans régression. Conflit de version = 409 et tests de concurrence réels.
  - Étant donné les accès public, client, invité et dispatcher, quand chaque acteur consulte le suivi, alors seules les données permises sont visibles ; aucune fuite pour accès hors périmètre, jeton révoqué/expiré ; débit public limité ; signature et GPS privés.
  - Étant donné un changement qui échoue avant commit, alors aucun événement ou notification externe incohérent n'est envoyé ; après commit/rejeu fiable, un seul effet logique. Vérifier outbox/déduplication lorsqu'applicable.
  - Étant donné le parcours dans les interfaces existantes, inspecter les trois langues, RTL et écran mobile, états de chargement/vide/erreur, gardes, messages ; démontrer succès et échec/replanification.
- Tester régulièrement les cas ciblés, build/lint/i18n frontend ; exécuter la suite backend Maven verify, architecture et intégration avant revue. Si Docker absent et tests intégrés ignorés, le dire explicitement : ne pas déclarer tout vert.

## Out of Scope

- International, douane, partenaire, hub/transfert, manifeste multi-expéditions, dépôt agence/relais et parcours multi-colis.
- COD, offres nécessitant OTP/autre modalité de preuve, dépôt autorisé avec photo spécifique. Ne pas contourner ces exigences.
- Retour expéditeur, relais après échec, frais nouvelle tentative/retour, enquête perte, gestion complète de stock/hub/transferts après incident. Le blocage des essais à la limite reste obligatoire.
- Tournées multi-arrêts, optimisation IA, GPS en temps réel, allocation géographique automatique d'agence, suggestions automatiques de chauffeur.
- Application React Native et fonctionnement hors connexion, file locale chiffrée, OTP hors ligne ; API idempotentes et horodatages préparent l'évolution.
- Reconstruction des modules existants, facturation/ERP Odoo, refonte architecture ou données historiques hors besoins du parcours. RLS globale non réalisée : prérequis avant production, pas un renoncement à l'exigence.

## Further Notes

### Sources de vérité

- Spécifications fonctionnelles LogiFlow : CLI-09, BUS-13/14/16, DRV-05/06/08/09 ; US-COM-08 ; US-DSP-01/02/04/05/07/08/10 ; US-DRV-02/03/04/05/06/08/09 ; US-VIS-05, US-DST-01/05, parcours client de confirmation, étiquetage et suivi.
- Règles RG-TR-02, 06, 10–14, 20–24, 40–44, 60–65 et notifications ; RG-DSP-01–06 ; RG-DRV-01–05 ; RG-DST-01. Règles des offres, données partagées et documents.
- Architecture backend, modèle BDD, contrat OpenAPI, glossaire partagé et skills techniques du projet. Le code indique l'état d'avancement, pas une dérogation silencieuse à la spec.

### Propositions techniques à confirmer avec la validation de cette spec

- Seuil de distance POD de 500 m avec justification en cas de dépassement/absence de géocodage fiable ; débit public de 20 recherches/min/IP configurable, valeurs proposées par les spécifications existantes.
- Frontière de commandes de scan dans tracking pour éviter un cycle ; contrat HTTP détaillé et stockage privé à définir/valider au ticket correspondant.
- Limites de durcissement RLS et absence de nouveau framework UI automatisé explicites pour cet incrément de développement ; aucun déploiement en production implicite.

### Definition of Done

Le client, dispatcher et chauffeur peuvent démontrer le trajet d'un colis depuis réservation confirmée jusqu'à preuve de livraison, ainsi qu'un échec motivé et une tentative autorisée, par les interfaces existantes et un historique sûr. Les tests comportementaux et d'architecture ont été exécutés selon la stratégie validée, API et docs alignées, limites signalées, tickets verticaux vérifiés un par un par TDD et revue contre spec.

Aucun développement applicatif avant approbation de cette spécification et de la liste des tickets. Ne pas écraser ni inclure dans un commit les modifications de travail préexistantes non liées.
