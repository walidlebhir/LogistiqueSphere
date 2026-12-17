---
name: tests-backend
description: Écrire et lancer les tests du backend logisphere — tests unitaires d'entité et de règles, tests de service, tests d'architecture Spring Modulith, tests d'intégration Testcontainers PostgreSQL, tests de sécurité (401/403/404 cross-tenant), concurrence et idempotence. À utiliser pour toute nouvelle fonctionnalité ou correction backend avant de la déclarer terminée.
---

# Tests backend

Existant : `src/test/java/org/saas/logisphere/` — `ArchitectureTest`, `LogisphereApplicationTests` et
`OnboardingIntegrationTests` (Testcontainers, ignorés sans Docker), tests d'entités (`BookingTest`, `ShipmentTest`,
`MissionTest`, `PaymentTest`, `QuoteTest`, `SettlementTest`, `SubscriptionTest`, `TenantTest`, `AppUserTest`),
tests de règles de service (`CarrierRulesTest`, `CustomerRulesTest`, `IdentityServiceTest`), `MoneyTest`, `IdsTest`.
Commande : `./mvnw verify` (Windows : `mvnw.cmd verify`). Un seul test : `./mvnw test -Dtest=BookingTest`.

## Pyramide attendue par fonctionnalité

| Niveau | Quoi | Outils | Où |
|---|---|---|---|
| Unitaire entité | transitions, gardes, calculs (argent, poids taxable) | JUnit 5, AssertJ, `Instant` fixe | `<module>/infrastructure/entity/XxxTest` |
| Unitaire service | contrôle d'accès, orchestration, événements publiés | JUnit + Mockito (ou faux repositories) | `<module>/service/XxxServiceTest` |
| Architecture | couches, dépendances inter-modules, pas de cycle | `ApplicationModules.of(...).verify()` | `ArchitectureTest` (déjà présent) |
| Module | un module démarré seul avec ses événements | `@ApplicationModuleTest` + `Scenario` | `<module>/XxxModuleTests` |
| Intégration | migrations Flyway + JPA réel + HTTP + sécurité | `@SpringBootTest`, Testcontainers PostgreSQL (`postgis/postgis:17-3.5`), MockMvc | `*IntegrationTests` |

## Cas obligatoires

1. **Règles de la spec** : un test par règle RG-* touchée, nommé avec la règle
   (`@DisplayName("RG-TR-34 : un devis expiré ne peut pas être réservé")`).
2. **Machine à états** : matrice complète des transitions (skill `machine-etats`).
3. **Isolation tenant** (RG-TR-12) : avec deux tenants A et B, un employé de A sur une ressource de B →
   **404** pour GET/PUT/POST action/DELETE ; liste de A sans élément de B.
4. **Sécurité** : sans jeton → 401 ; mauvais rôle → 403 ; ADMIN sans MFA → 403 `MFA_REQUIRED` (quand la MFA sera là) ;
   `/internal/**` sans clé ou mauvaise clé → 401.
   ```java
   mvc.perform(get("/api/v1/tenants/{t}/vehicles/{v}", tenantB, vehicleOfB)
           .with(jwt().jwt(j -> j.subject(userOfA.toString()))))
      .andExpect(status().isNotFound());
   ```
5. **Concurrence** : deux mises à jour avec la même `version` → une 200, une 409 ; deux affectations simultanées
   du même chauffeur → une seule réussit (threads + `CountDownLatch` sur Testcontainers).
6. **Idempotence** : même `Idempotency-Key` deux fois → même id, une seule ligne ; webhook/inbox rejoué → effet unique.
7. **Outbox** : rollback métier ⇒ aucune ligne d'outbox ; commit ⇒ une ligne `PENDING`.
8. **Argent** : arrondi `HALF_EVEN`, devise obligatoire, pas de mélange de devises (cf. `MoneyTest`).

## Règles d'écriture

- Temps contrôlé : injecter `Clock.fixed(...)` ; jamais `Thread.sleep` pour attendre une expiration.
- Données de test construites par les fabriques des entités (`Booking.draft(...)`), pas par réflexion.
- Un test d'intégration nettoie ce qu'il crée ou utilise des identifiants uniques (UUIDv7) pour rester indépendant.
- Pas de dépendance à l'ordre d'exécution. Pas d'accès réseau externe (PSP, Odoo) : faux client ou WireMock.
- Le conteneur PostgreSQL est partagé (`@ServiceConnection` + conteneur statique) pour garder des tests rapides.

## Étapes

1. Lister les règles RG-* et critères d'acceptation de la tâche.
2. Écrire d'abord les tests unitaires d'entité (rapides), puis service, puis 1–2 tests d'intégration bout-en-bout.
3. `./mvnw verify` ; si Docker absent, les tests Testcontainers sont ignorés : **le signaler**, ne pas conclure « tout passe ».
4. En cas d'échec, ne relancer que les tests en échec (`-Dtest=...`) jusqu'à correction, puis la suite complète une fois.

## Checklist

- [ ] Chaque règle RG-* modifiée a au moins un test.
- [ ] Tests 401/403/404 cross-tenant pour chaque nouvel endpoint privé.
- [ ] `ArchitectureTest` passe.
- [ ] Les tests d'intégration ont réellement tourné (Docker présent) — sinon dit explicitement.
- [ ] Jamais de test désactivé (`@Disabled`) pour « faire passer » la CI.
