# 03: Affecter manuellement une agence

**What to build:** Un ADMIN ou dispatcher global sélectionne l'agence responsable d'une expédition non affectée ; cette expédition devient disponible pour le dispatcher de l'agence concernée.

**Blocked by:** 01 — Afficher les collectes à planifier

**Status:** needs-triage

- [x] Une agence active du même transporteur peut être sélectionnée dans l'interface Business ; l'agence responsable est persistée et visible.
- [x] Avant rattachement, seuls les acteurs globaux autorisés voient l'expédition ; après rattachement, le bon dispatcher d'agence la voit et les autres agences ne la voient pas.
- [x] Une agence inconnue, inactive ou d'un autre tenant ne peut pas être utilisée ; aucune donnée étrangère divulguée.
- [x] Le service contrôle rôle, tenant, périmètre et version ; une modification concurrente est rejetée avec 409 et l'interface recharge.
- [x] L'action est auditée et la file se met à jour sans affectation géographique automatique.
- [ ] Tests d'intégration avec deux tenants et deux agences ; migrations/contrat/API et écrans alignés.

## Comments

### 2026-12-26 - Contrat de réalisation (spec et ticket approuvés)

- GET /api/v1/tenants/{tenantId}/pickup-planning : ajout de version à chaque ligne.
- POST /api/v1/tenants/{tenantId}/pickup-planning/{shipmentId}/assign-agency : corps { agencyId, version }, 200 { shipmentId, agencyId, version }. Rôles ADMIN ou DISPATCHER global ; 401, 403 mauvais rôle, 404 hors périmètre/ressource ou agence active introuvable, 400 validation, 409 version/état incompatible. Pas de réaffectation dans ce ticket.
- Frontières TDD déjà approuvées : API REST publique, test de concurrence PostgreSQL et vérification de l'interface existante. Audit transactionnel SHIPMENT_AGENCY_ASSIGNED ; aucun accès direct à un autre module.

### 2026-12-26 - Implémentation et vérification

- Cycle RED/GREEN 1 : absence de version dans la file, puis projection versionnée, commande REST et rattachement persisté dans Shipment ; accès global uniquement et visibilité de l'agence sélectionnée. Audit synchrone SHIPMENT_AGENCY_ASSIGNED.
- Cycle RED/GREEN 2 : garde de réaffectation et code traduisible PICKUP_NOT_ASSIGNABLE ; validation des agences inconnue/fermée/étrangère et des erreurs 401/403/404/409. Le test de concurrence avec deux agences donne un unique 200, un 409, une version incrémentée et une seule entrée d'audit.
- Agence contrôlée par interface publique carrier (verrou de lecture pour éviter une fermeture durant le rattachement) ; dispatch contrôle rôle/périmètre ; shipment contrôle état, éligibilité, version et mission active. Aucune migration supplémentaire : V38 contient agency_id et l'agrégat est déjà versionné. Aucun rattachement automatique ou réaffectation.
- UI Business : action d'affectation sur les seules lignes non affectées visibles aux acteurs globaux ; sélection des agences actives, contrôle de version, fermeture de la boîte et rechargement sur conflit ; textes fr/ar/en et action d'audit traduits. Mock : réservation B2B réelle simulée -> acceptation -> rattachement -> filtre agence -> conflit de version, PASS.
- 18/18 tests REST réussis sur la base PostgreSQL 18.6 locale de test, 39 migrations validées. Suite Maven verify : BUILD SUCCESS, 256 tests recensés, 210 réussis, 0 échec/erreur, 46 ignorés (Testcontainers indisponible). Architecture Modulith sans cycle. Copie temporaire des tests locaux retirée du dossier source.
- Front : build et lint réussis (2 avertissements préexistants), contrôle i18n 1378 clés fr/en/ar réussi. OpenAPI YAML contrôlé avec ses routes, DTO et erreurs. Contrat documenté manuellement, non réexporté intégralement depuis Springdoc.
- Dernier critère non coché : tests Testcontainers ignorés avec Docker arrêté ; contrôle visuel desktop/mobile/RTL non terminé. Le backend et le mock ont été vérifiés ; ne pas présenter la fonctionnalité comme validée pour production. Aucun commit : .git en lecture seule.
