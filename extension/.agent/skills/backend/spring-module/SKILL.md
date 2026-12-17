---
name: spring-module
description: Créer ou compléter un module Spring Modulith du backend logisphere (controller, service, dto, infrastructure/entity, repository, package-info). À utiliser dès qu'on ajoute une fonctionnalité métier dans un module (booking, shipment, dispatch, payment…) ou qu'on crée un nouveau module.
---

# Créer / compléter un module logisphere

Backend : monolithe modulaire **Spring Boot 4.2 / Spring Modulith 2.2 / Java 21**, une base PostgreSQL,
**un schéma par module**. Référence : `logisphere/docs/ARCHITECTURE.md` §1–3.

## Règles non négociables

1. Arborescence fixe :
   ```text
   org/saas/logisphere/<module>/
     package-info.java          @ApplicationModule(displayName, allowedDependencies)
     controller/                REST uniquement (package-private)
     service/                   logique applicative, transactions, contrôle d'accès, événements (API publique)
     dto/                       records : requêtes, réponses, événements (API publique)
     infrastructure/entity/     entités JPA encapsulées + enums d'état
     infrastructure/repository/ Spring Data JPA
     infrastructure/client/     clients externes (seulement payment, odoointegration, externalintegration, notification, document)
   ```
2. Sens des appels : `controller → service → repository → entity`. Un contrôleur ne touche jamais un repository ni une entité.
   Un service renvoie **des DTO, jamais une entité**. Vérifié par `ArchitectureTest`.
3. Entre modules : seuls `service` et `dto` sont visibles. Déclarer chaque dépendance dans `allowedDependencies`
   (`"tenant::service", "tenant::dto"`), **sans cycle** (graphe §3 d'ARCHITECTURE.md). Pas de FK vers un autre
   module sauf les liens délibérés (`tenant_id`, `app_user`, liens structurants listés) : sinon un simple `UUID`.
4. Entités encapsulées : pas de setters, constructeur `protected` pour JPA, **fabrique nommée** (`Booking.draft(...)`)
   et **méthodes métier** (`confirm`, `cancel`) qui vérifient la transition et lèvent `InvalidStateTransitionException`.
5. Identifiants UUIDv7 générés par l'application : `Ids.newId()` ; l'entité hérite de `BaseEntity`
   (ou `AuditableEntity` si modifiable ; jamais pour les tables en ajout seul).
6. Argent : `Money` / `BigDecimal` `NUMERIC(14,2)` + devise ISO 4217, arrondi `HALF_EVEN` (RG-TR-30).
7. Temps : injecter `Clock` (bean de `shared/config/ClockConfiguration`), jamais `Instant.now()` direct ; stockage UTC.

## Étapes

1. **Lire la spec** : fichier acteur dans `extension/specifications/` + `00_regles_transverses.md` + table(s) dans
   `extension/conception_bdd/conception_base_de_donnees.md`. Lister les règles RG-* concernées.
2. **Migration** : si la table manque ou change → skill `flyway-migration` (nouveau `V<n>__...sql`, jamais modifier un ancien).
3. **Entité** dans `infrastructure/entity/` :
   - `@Table(name = "...", schema = "<module>")`, colonnes alignées exactement sur la migration (`ddl-auto: validate`).
   - `@Enumerated(EnumType.STRING)` pour les statuts (et `CHECK` SQL identique).
   - `@Version Long version` si agrégat concurrent (booking, shipment, mission, vehicle, payment, settlement, tenant).
   - Implémenter `TenantOwned` si la donnée est privée à un transporteur (`tenant_id` `updatable = false`).
4. **Repository** : méthodes **toujours filtrées par tenant** pour les données privées
   (`Optional<Mission> findByTenantIdAndId(UUID tenantId, UUID id)`), jamais `findById` nu exposé à un service.
   Voir skill `multi-tenant-isolation`.
5. **DTO** (records) dans `dto/` : `XxxRequest` avec Jakarta Validation (`@NotNull`, `@Size`, `@Email`…),
   `XxxView` pour les réponses, événements au passé (`BookingConfirmed`). Jamais d'entité dans un DTO.
6. **Service** (`@Service`, public) :
   - `@Transactional` sur les méthodes d'écriture, `@Transactional(readOnly = true)` sur les lectures (skill `transactions-concurrence`).
   - En tête de chaque méthode : résoudre l'appelant et vérifier **appartenance + rôle** côté serveur
     (`tenantService.requireRole(userId, tenantId, Role.ADMIN, Role.SALES)`), skill `securite-authentification`.
   - Charger → appeler la méthode métier de l'entité → `save` → publier l'événement (`ApplicationEventPublisher`).
   - Mapper l'entité en DTO avant de sortir.
7. **Écouteurs** d'autres modules : `@ApplicationModuleListener` dans `service/XxxEventListener`, **idempotent**,
   qui appelle une méthode du service (ne modifie pas les données directement).
8. **Contrôleur** (`@RestController`, package-private) sous `/api/v1/<ressource>` : `@Valid @RequestBody`,
   `@AuthenticationPrincipal Jwt jwt` → `CurrentUser.id(jwt)`, délègue au service. Contrat : skill `api-contract`.
9. **package-info.java** : mettre à jour `allowedDependencies` ; marquer `service` et `dto` `@NamedInterface` si nouveau module.
10. **Tests** : skill `tests-backend` (test unitaire d'entité, test de service, test d'isolation tenant, `ArchitectureTest`).
11. Mettre à jour `logisphere/docs/ARCHITECTURE.md` (tableau §2, endpoints §8, limites §7).

## Modèle de service

```java
@Service
@Transactional(readOnly = true)
public class MissionService {
    private final MissionRepository missions;
    private final TenantService tenants;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public MissionView start(UUID userId, UUID tenantId, UUID missionId) {
        tenants.requireRole(userId, tenantId, Role.DRIVER, Role.DISPATCHER); // 404 si non membre
        Mission mission = missions.findByTenantIdAndId(tenantId, missionId)
                .orElseThrow(() -> new NotFoundException("Mission introuvable"));
        mission.start(clock.instant());                                    // vérifie la transition
        events.publishEvent(new MissionStarted(mission.getId(), tenantId, clock.instant()));
        return MissionView.from(mission);
    }
}
```

## Checklist avant de terminer

- [ ] `./mvnw verify` passe, dont `ArchitectureTest` (pas de cycle, pas d'accès interne inter-modules).
- [ ] Aucune entité renvoyée hors du module ; aucun repository injecté dans un contrôleur.
- [ ] Chaque requête sur une donnée privée filtre par `tenant_id` ; un id d'un autre tenant donne **404**.
- [ ] Transitions d'état refusées → 409 ; validation → 400 ; règle métier → 422 (`ApiExceptionHandler`).
- [ ] Actions sensibles journalisées (`audit`, RG-TR-60).
- [ ] ARCHITECTURE.md à jour.
