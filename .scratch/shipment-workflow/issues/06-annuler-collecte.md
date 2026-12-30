# 06: Annuler une mission et remettre le colis à planifier

**What to build:** Le dispatcher peut annuler une collecte non exécutée et retrouver le colis dans le travail à planifier.

**Blocked by:** 05 — Créer une mission de collecte liée au colis

**Status:** needs-triage

- [x] L'annulation d'une mission PICKUP admissible exige le motif et respecte la machine à états existante.
- [x] La mission est CANCELLED, l'affectation active éventuelle est libérée/révoquée et l'historique est conservé ; le chauffeur est notifié si applicable.
- [x] Si le colis n'a pas été collecté, il réapparaît dans la file ; une nouvelle mission peut être créée sans doublon actif.
- [x] Une collecte déjà confirmée ne revient pas dans la file et une annulation interdite ne modifie ni garde ni statut de transport.
- [x] Le dispatcher hors périmètre est refusé ; opérations concurrentes/rejouées ne créent pas d'état incohérent.
- [ ] Tests API/intégration et vérification UI de l'annulation, du retour file et des conflits.

### 2026-12-29 - Implementation et verification

- RED : une collecte deja effectuee et mission PLANNED renvoyait 200 au lieu de 409. GREEN : controle shipment et parcel sous verrou ; meme motif rejoue idempotent, aucun changement transport/garde, historique conserve et affectation REVOKED.
- Test REST : annulation interdite apres collecte, rejet hors agence, motif obligatoire, annulation d une proposition acceptee, rejeu, notification interne dedupliquee, retour file, nouvelle planification sans nouveau segment.
- 25/25 tests PostgreSQL 18.6 locaux pour les tickets 01-07, 6/6 architecture Spring Modulith. Mock du parcours complet et build/lint/i18n valides.
- UI existante et mock relies ; verification visuelle navigateur desktop/mobile/RTL et execution CI Testcontainers restent a faire. Aucun commit.

- Verification finale : Maven verify BUILD SUCCESS (263 tests recenses, 210 executes avec succes, 53 ignores faute de Docker ; 0 echec/erreur). Les 25 tests du workflow ont egalement ete executes et reussis sur PostgreSQL local hors Testcontainers. Build frontend reussi, 1401 cles i18n fr/en/ar, lint 2 avertissements preexistants, smoke mock et OpenAPI (114 chemins) valides. Copie temporaire de la classe de test locale retiree des sources.
