---
name: multi-tenant-isolation
description: Garantir l'isolation des données entre transporteurs (tenants) dans logisphere — tenant_id, contrôle d'appartenance côté serveur, repositories filtrés, 404 pour un autre tenant, données partagées objet par objet, et RLS PostgreSQL (set_config local, FORCE ROW LEVEL SECURITY, rôles séparés). À utiliser pour toute table, requête ou endpoint qui touche une donnée privée ou partagée d'un transporteur, et pour auditer l'isolation.
---

# Isolation multi-tenant

Références : RG-TR-02, 10, 11, 12, 13, 14 (`00_regles_transverses.md`), `conception_base_de_donnees.md`
(« RLS : politique `tenant_id = current_setting('app.tenant_id')::uuid` sur les tables privées »),
`ARCHITECTURE.md` §7 (**RLS pas encore en place** : isolation actuelle = filtre applicatif seulement).

## Classification des données (RG-TR-11)

| Classe | Exemples | Règle d'accès |
|---|---|---|
| Publique | carrier publié, zones, offres `PUBLISHED`, avis approuvés | lecture sans tenant ; jamais les colonnes privées |
| Privée transporteur | vehicle, driver, employee, agency, hub, rate_card, mission, incident, usage_counter, clients propres | `tenant_id` NOT NULL + filtre + RLS |
| Partagée | booking, shipment, transport_leg | contrôle **objet par objet** : client propriétaire, tenant transporteur, `operator_tenant_id` du segment |
| Globale | app_user, outbox, référentiels | pas de RLS ; accès par service dédié |

## Couche 1 — contrôle applicatif (obligatoire partout)

1. **Le tenant vient du chemin, jamais d'un champ du corps** : `/api/v1/tenants/{tenantId}/...`. Le `tenantId`
   envoyé par le client n'est **jamais** cru : le service appelle d'abord
   `tenantService.requireMembership(userId, tenantId)` (ou `requireRole(...)`), qui relit l'appartenance en base
   (le JWT ne contient ni tenant ni rôle — ARCHITECTURE §8 — donc une révocation est immédiate).
2. Non-membre ou ressource d'un autre tenant → **404** (`NotFoundException`), pas 403 (RG-TR-12).
   Membre sans le bon rôle → 403.
3. **Repositories** : chaque méthode sur une table privée prend `tenantId` en premier paramètre.
   ```java
   Optional<Vehicle> findByTenantIdAndId(UUID tenantId, UUID id);
   Page<Vehicle> findByTenantIdAndStatus(UUID tenantId, VehicleStatus status, Pageable page);
   ```
   Interdit : `findById`, `findAll`, `deleteById` sur une entité `TenantOwned` hors tests.
4. Entité : implémente `TenantOwned`, `tenant_id` `updatable = false` ; la fabrique reçoit le tenant vérifié.
5. Contraintes d'unicité **par tenant** : `UNIQUE (tenant_id, plate_number)`, `UNIQUE (tenant_id, code)`.
6. Références croisées : quand une mission référence un véhicule, vérifier que **le véhicule est du même tenant**
   (`vehicles.findByTenantIdAndId(tenantId, vehicleId)`), sinon 404. Une FK seule ne le garantit pas.
7. Données partagées : méthode d'accès explicite par rôle, ex. pour un segment :
   le partenaire (`operator_tenant_id`) ne voit que adresses du segment, colis du segment, contact, statut —
   **jamais** prix client ni commission (RG-TR-14) → DTO dédié `LegViewForOperator`.
8. Jobs et écouteurs : pas d'utilisateur, mais toujours un `tenantId` explicite issu de l'événement.

## Couche 2 — RLS PostgreSQL (à mettre en place avant la production)

### Migration type (nouvelle version `V<n>__rls_<module>.sql`)

```sql
ALTER TABLE fleet.vehicle ENABLE ROW LEVEL SECURITY;
ALTER TABLE fleet.vehicle FORCE ROW LEVEL SECURITY;      -- s'applique aussi au propriétaire de la table

CREATE POLICY tenant_isolation ON fleet.vehicle
    USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
```

- `current_setting(..., true)` renvoie NULL/'' si non défini → `NULLIF` évite l'erreur de cast et **aucune ligne n'est visible**
  (échec fermé).
- Tables concernées en priorité : vehicle, driver, employee, agency, hub, rate_card, mission, driver_assignment,
  incident, usage_counter, puis les autres tables privées.
- Tables partagées (booking, shipment) : politique plus riche (tenant **ou** opérateur de segment **ou** accès client
  via `app.customer_id`) — à concevoir explicitement, ou rester en contrôle applicatif documenté.

### Rôles PostgreSQL

| Rôle | Usage | Droits |
|---|---|---|
| `logisphere_owner` | Flyway (migrations) | propriétaire des schémas |
| `logisphere_app` | application | `SELECT/INSERT/UPDATE/DELETE`, **pas** propriétaire, **pas** `BYPASSRLS` |
| `logisphere_system` (optionnel) | jobs globaux (outbox, réconciliation, /internal) | `BYPASSRLS` ou politique `app.bypass = 'on'`, utilisé par une DataSource séparée |

Configurer `spring.flyway.user/password` (owner) distincts de `spring.datasource.*` (app).

### Positionner le tenant à chaque transaction

Le pool Hikari réutilise les connexions : utiliser `set_config(..., true)` (**local à la transaction**, effacé au
commit/rollback), jamais `SET` de session.

```java
// shared/… ou tenant/service : appelé APRÈS requireMembership, dans la transaction du service
public void bindTenant(UUID tenantId) {
    entityManager.createNativeQuery("select set_config('app.tenant_id', :t, true)")
            .setParameter("t", tenantId.toString())
            .getSingleResult();
}
```

Options d'intégration : appel explicite en tête de chaque méthode de service privée au tenant (simple, lisible),
ou aspect `@TenantScoped` ordonné **après** l'intercepteur transactionnel. Vérifier qu'il s'exécute bien dans la
transaction (sinon le réglage est perdu).

## Étapes pour une nouvelle table / un nouvel endpoint

1. Classer la donnée (tableau ci-dessus).
2. Migration : `tenant_id UUID NOT NULL REFERENCES tenant.tenant(id)`, index commençant par `tenant_id`,
   unicités par tenant, politique RLS (quand la couche 2 est active).
3. Entité `TenantOwned`, repository filtré, service avec `requireRole` + `bindTenant`.
4. DTO de sortie distincts selon le public (propriétaire / opérateur / client / public).
5. Tests (skill `tests-backend`) : deux tenants A et B ; un utilisateur de A qui demande un id de B reçoit **404** sur
   GET, PUT, DELETE et actions ; une liste de A ne contient jamais de ligne de B ; avec RLS, une requête native sans
   `app.tenant_id` ne renvoie **aucune** ligne.

## Checklist d'audit rapide

- [ ] `grep -rn "findById\|findAll(" src/main/java` sur les modules à données privées : chaque occurrence justifiée.
- [ ] Aucun `tenantId` lu depuis un `@RequestBody`.
- [ ] Chaque contrôleur sous `/tenants/{tenantId}` → service qui appelle `requireMembership/requireRole`.
- [ ] Les réponses partenaire n'exposent ni prix client ni commission.
- [ ] Les logs n'affichent pas de données d'un tenant dans un contexte d'un autre (MDC `tenantId`).
