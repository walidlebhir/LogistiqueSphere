# 07: Affecter un chauffeur et un véhicule

**What to build:** Le dispatcher propose une affectation manuelle réalisable pour une mission de collecte liée à un colis.

**Blocked by:** 05 — Créer une mission de collecte liée au colis

**Status:** needs-triage

- [x] Réutiliser la sélection existante des chauffeurs et véhicules autorisés, disponibles et appartenant au tenant ; créer une proposition PROPOSED.
- [x] Vérifier permis, catégorie, compétences si requises, documents véhicule, disponibilité, capacité applicable au colis et conflits de créneau ; les cas invalides sont bloqués.
- [x] Une proposition ne met pas la mission ASSIGNED avant acceptation ; l'option directe existante ne contourne pas cette règle pour ce parcours.
- [x] L'affectation active est unique et le contrôle des conflits tient lors de requêtes concurrentes.
- [x] Le chauffeur proposé reçoit la proposition ; les informations personnelles non nécessaires avant acceptation restent masquées.
- [ ] Tests API d'affectation admissible/invalide, conflit, rôle/tenant et UI existante.

### 2026-12-29 - Implementation et verification

- Proposition PROPOSED uniquement pour collecte liee, acceptation chauffeur indispensable (422 si directe). Ressources tenant/perimetre, chauffeur ACTIVE/AVAILABLE, permis/categorie, documents vehicule, capacite poids et volume si dimensions connues, competences FRAGILE/ADR si requises, conflits PROPOSED/ACCEPTED controles. Vehicule IN_USE du chauffeur en service accepte ; autres vehicules IN_USE refuses.
- Verrous mission -> shipment -> driver -> vehicle ; test concurrence deux chauffeurs meme vehicule : un 200 et un 409. RED reaffectation : unique index 23505 ; GREEN revoke + flush avant INSERT dans une transaction, historique conserve.
- Notification IN_APP transactionnelle dedupliquee (V40) pour proposition, retrait et annulation ; API privee exacte DRIVER, tenant et destinataire ; UI Ma journee. Pas d envoi externe. Pas d attribut chaine du froid dans le parcours actuel ; aucun besoin frigorifique invente. Documents non renseignes suivent la semantique Fleet existante.
- 25/25 tests REST PostgreSQL 18.6 locaux, 6/6 architecture ; parcours mock proposition -> acceptation -> annulation -> notification -> retour file. Build/lint/i18n valides.
- Verification visuelle desktop/mobile/RTL et CI Testcontainers restent a faire. Aucun commit.

- Verification finale : Maven verify BUILD SUCCESS (263 tests recenses, 210 executes avec succes, 53 ignores faute de Docker ; 0 echec/erreur). Les 25 tests du workflow ont egalement ete executes et reussis sur PostgreSQL local hors Testcontainers. Build frontend reussi, 1401 cles i18n fr/en/ar, lint 2 avertissements preexistants, smoke mock et OpenAPI (114 chemins) valides. Copie temporaire de la classe de test locale retiree des sources.
