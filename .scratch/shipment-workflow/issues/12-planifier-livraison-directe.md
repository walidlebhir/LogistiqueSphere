# 12: Planifier la mission de livraison directe

**What to build:** Après collecte, le dispatcher planifie manuellement la livraison sur le segment direct et affecte le même chauffeur et véhicule, sans transfert par hub.

**Blocked by:** 10 — Enregistrer la preuve et confirmer la collecte

**Status:** needs-triage

- [x] Seul un colis effectivement PICKED_UP de l'expédition et du segment concernés peut être planifié pour le chemin nominal.
- [x] La mission DELIVERY référence le même segment et colis, avec date/créneau ; sélection du même chauffeur/véhicule et contrôles d'affectation existants.
- [x] Le chauffeur doit accepter la nouvelle affectation avant de démarrer ; aucune création de livraison active dupliquée pour le colis.
- [x] Une livraison avant collecte, une référence étrangère ou un acteur hors périmètre sont refusés sans modification.
- [x] Après planification, la mission apparaît dans les vues Business et Driver ; aucun statut IN_TRANSIT/OUT_FOR_DELIVERY n'est prématurément appliqué.
- [x] Tests API/intégration des gardes, liens, acceptation, conflits, sécurité et interface.


## Comments

**TDD 29/12/2026** : RED endpoint absent (404). GREEN test intégration + 6 tests Modulith (7/7), création atomique DELIVERY/PROPOSED depuis collecte scannée, même colis/segment/chauffeur/véhicule, doublon et périmètre, acceptation/démarrage sans transition de garde. Interface React (planification manuelle depuis la liste de missions, date/créneau, proposition du couple initial), simulation et i18n 1452 clés; lint et build réussis. Workflow mock de bout en bout réussi. Reste validation manuelle navigateur/CI Docker.

Validation commune finale : 33 tests d’intégration PostgreSQL + 6 tests d’architecture = 39 tests réussis.

Maven verify : BUILD SUCCESS, 271 tests, 210 réussis, 61 ignorés faute de Docker. Les 33 tests métier concernés ont été exécutés séparément sur PostgreSQL local.
