---
name: api-contract
description: Concevoir et documenter un endpoint REST de logisphere en contract-first OpenAPI (springdoc 3) — URL, verbes, DTO records validés, codes HTTP, ProblemDetail RFC 9457, pagination, Idempotency-Key, versionnement, compatibilité. À utiliser avant d'écrire un contrôleur ou quand le front/mobile/partenaire a besoin d'un nouveau contrat.
---

# Contrat d'API (OpenAPI, contract-first)

Références : `ARCHITECTURE.md` §8 (endpoints existants), `shared/web/ApiExceptionHandler.java`,
`pom.xml` (`springdoc-openapi-starter-webmvc-ui` 3.2.1 → `/v3/api-docs`, `/swagger-ui.html`),
fichiers acteurs de `extension/specifications/` (sections fonctionnalités et règles).

## Démarche contract-first

1. Écrire d'abord le contrat (tableau endpoint + DTO + erreurs) dans le plan de la fonctionnalité
   (skill `spec-to-plan`) et le faire valider.
2. Implémenter contrôleur + DTO annotés ; springdoc génère `/v3/api-docs`.
3. Exporter le contrat : `curl localhost:8081/v3/api-docs.yaml > logisphere/docs/openapi.yaml` et le versionner :
   le diff du fichier en revue montre tout changement de contrat.
4. Le front génère son client depuis ce fichier (skill `api-client`).

## Conventions d'URL

| Cas | Forme |
|---|---|
| Préfixe | `/api/v1/...` (public/app), `/internal/...` (Odoo, clé interne) |
| Ressource privée d'un transporteur | `/api/v1/tenants/{tenantId}/vehicles/{vehicleId}` |
| Ressource du client connecté | `/api/v1/customers/me/...` |
| Action de transition d'état | `POST /api/v1/tenants/{tenantId}/bookings/{id}/accept` (verbe métier, pas `PATCH status`) |
| Collections | pluriel, kebab-case : `coverage-zones` |
| Suivi invité | `/api/v1/public/tracking/{guestToken}` |

## Verbes et codes

| Opération | Verbe | Succès | Erreurs typiques |
|---|---|---|---|
| Lire | GET | 200 | 404 (inexistant **ou autre tenant**, RG-TR-12) |
| Lister | GET + `page`, `size` (≤ 100), `sort` | 200 + page | 400 |
| Créer | POST | 201 + `Location` | 400, 409 (doublon), 402/403 (quota, RG-TR-50), 422 |
| Remplacer | PUT | 200 | 409 (version), 422 |
| Action métier | POST `/…/{action}` | 200 | 409 (transition interdite), 422 |
| Supprimer | DELETE | 204 | 404, 409 |
| Non authentifié / sans rôle | — | — | 401 / 403 |
| Débit | — | — | 429 + `Retry-After` |

Format d'erreur unique : `ProblemDetail` (`type`, `title`, `status`, `detail`, + `errors` champ → message pour 400).
Ajouter une propriété `code` stable (ex. `QUOTE_EXPIRED`, `MFA_REQUIRED`, `QUOTA_EXCEEDED`) pour que le front
affiche un message traduit sans analyser `detail`.

## DTO

- `record` Java dans `<module>/dto`. Entrée : `CreateVehicleRequest` ; sortie : `VehicleView` ; jamais d'entité.
- Validation Jakarta sur chaque champ d'entrée (`@NotBlank`, `@Size(max=…)`, `@Pattern`, `@Positive`, `@Email`,
  `@Valid` sur objets imbriqués). Pas de `tenantId` dans le corps : il vient du chemin.
- Montants : `{ "amount": "125.50", "currency": "MAD" }` (chaîne ou nombre décimal, jamais `double`).
- Dates : ISO-8601 UTC (`2026-12-15T10:00:00Z`) ; dates métier `YYYY-MM-DD`.
- Enums en chaînes majuscules identiques à la base.
- Concurrence : exposer `version` dans la vue et l'exiger dans les requêtes de modification (ou `ETag`/`If-Match`).
- Champs sensibles filtrés selon le public (vue partenaire sans prix ni commission, RG-TR-14).

## Idempotence HTTP

- `POST` rejouable (création de réservation, paiement, actions mobiles) : en-tête `Idempotency-Key` (UUID, ≤ 100 car.)
  obligatoire et documenté ; même clé + même corps → même réponse ; même clé + corps différent → 422.
  Implémentation : skill `transactions-concurrence` §3.

## Annotations springdoc

```java
@Operation(summary = "Accepter une réservation", description = "PENDING_ACCEPTANCE → CONFIRMED. Rôles : ADMIN, SALES.")
@ApiResponse(responseCode = "200", description = "Réservation confirmée")
@ApiResponse(responseCode = "404", description = "Inconnue ou d'un autre transporteur",
        content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "409", description = "Transition interdite ou version périmée")
@PostMapping("/{bookingId}/accept")
BookingView accept(@PathVariable UUID tenantId, @PathVariable UUID bookingId,
                   @Valid @RequestBody AcceptBookingRequest body, @AuthenticationPrincipal Jwt jwt) { … }
```

Déclarer le schéma de sécurité `bearerAuth` (JWT) et `internalApiKey` (en-tête) dans une config OpenAPI globale.

## Compatibilité

- Changement **compatible** (ajout de champ optionnel en sortie, nouvel endpoint) : autorisé en v1.
- Changement **cassant** (renommer/supprimer un champ, rendre obligatoire, changer un code) : interdit en v1 ;
  nouvelle version `/api/v2/...` ou période de dépréciation (`@Deprecated` + `Deprecation`/`Sunset`).
- L'app chauffeur (mobile, versions anciennes en circulation) impose une rétrocompatibilité stricte.

## Checklist

- [ ] Endpoint décrit dans le plan, rôles et règles RG-* cités dans `description`.
- [ ] Tous les codes d'erreur documentés ; `ProblemDetail` + `code` stable.
- [ ] Validation sur chaque champ d'entrée ; pas de `tenantId` dans le corps.
- [ ] Pagination bornée sur les listes.
- [ ] `docs/openapi.yaml` régénéré et diff relu ; tableau §8 d'ARCHITECTURE.md mis à jour.
