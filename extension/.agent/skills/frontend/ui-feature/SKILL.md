---
name: ui-feature
description: Créer un écran ou une fonctionnalité dans les applications web React/TypeScript de LogiFlow (Marketplace pour les clients, Business pour les transporteurs) — structure par feature, routes protégées par rôle, formulaires validés, états chargement/erreur/vide, accessibilité, i18n. À utiliser pour toute nouvelle page, formulaire, tableau ou parcours web.
---

# Fonctionnalité d'interface web (React / TypeScript)

Applications (`LogiFlow_Specifications_Fonctionnelles.md` §1) : **Marketplace** (visiteur, particulier, B2B,
destinataire) et **Business** (admin, commercial, dispatcher, agent, comptable, responsable flotte) en
React/TypeScript ; **Driver** en React Native (skill `driver-mobile-offline`). Le dossier `web/` est encore vide.

## Stack recommandée (à confirmer à la création du projet, puis à figer ici)

Vite + React + TypeScript `strict` · React Router · TanStack Query (données serveur) · react-hook-form + zod
(formulaires) · i18next (fr/ar/en) · client API généré depuis OpenAPI (skill `api-client`) · Vitest +
Testing Library · Playwright (parcours) · ESLint + Prettier. Un monorepo `web/` (pnpm workspaces) avec
`apps/marketplace`, `apps/business`, `packages/api-client`, `packages/ui`, `packages/i18n` évite la duplication.

## Structure d'une fonctionnalité

```text
apps/business/src/features/fleet/
  routes.tsx              routes de la feature (lazy), garde de rôle
  pages/VehicleListPage.tsx
  pages/VehicleFormPage.tsx
  components/VehicleStatusBadge.tsx
  api.ts                  hooks TanStack Query (useVehicles, useCreateVehicle) au-dessus du client généré
  schema.ts               schémas zod des formulaires (alignés sur les DTO)
  i18n/fr.json ar.json en.json
  __tests__/
```

## Règles

1. **Le serveur décide** (RG-TR-13) : masquer un bouton selon le rôle est du confort, pas de la sécurité. Toujours gérer 403/404 renvoyés par l'API.
2. **Contexte tenant explicite** (RG-TR-02) dans Business : sélecteur de tenant, `tenantId` dans l'URL
   (`/t/:tenantId/fleet`), et dans chaque appel API. Changer de tenant vide le cache TanStack Query.
3. Routes protégées : `RequireAuth` (jeton valide) puis `RequireRole roles={['ADMIN','FLEET_MANAGER']}` ;
   les rôles viennent de `GET /api/v1/tenants/mine`, pas du JWT.
4. Chaque écran gère **quatre états** : chargement (squelette), erreur (message traduit depuis `code` du ProblemDetail +
   « Réessayer »), vide (explication + action), données.
5. Formulaires : schéma zod reprenant les contraintes du DTO (tailles, formats ICE 15 chiffres, téléphone, devise) ;
   erreurs 400 du serveur (`errors` champ → message) affichées sous le champ ; bouton désactivé pendant l'envoi.
6. **Concurrence** : envoyer la `version` lue ; sur 409, afficher « modifié par quelqu'un d'autre » et recharger (RG-TR-42).
7. **Idempotence** : générer un `Idempotency-Key` (UUID) **une fois par intention** (à l'ouverture du formulaire de
   réservation/paiement) et le réutiliser en cas de nouvel essai.
8. Quotas (RG-TR-50) : sur 402/403 `QUOTA_EXCEEDED`, message explicite + lien « changer d'offre ». Statut `PAST_DUE` → bannière.
9. Argent : afficher avec `Intl.NumberFormat(locale, { style: 'currency', currency })` ; ne jamais calculer un prix
   côté client (le serveur fait foi, devis figé RG-TR-33).
10. Dates : reçues en UTC, affichées dans le fuseau de l'utilisateur/tenant (`Intl.DateTimeFormat` + `timeZone`) (RG-TR-06).
11. Données minimales : ne pas afficher de données personnelles inutiles ; pas de données sensibles dans l'URL ni dans `localStorage`.
12. Accessibilité : composants sémantiques, labels associés, focus visible, navigation clavier, contrastes AA, `aria-live` pour les erreurs.
13. Tous les textes via i18n (skill `i18n-rtl`) ; aucun texte en dur.

## Étapes

1. Lire la section acteur dans `extension/specifications/<nn>_<acteur>.md` (fonctionnalités, règles, critères).
2. Vérifier que les endpoints existent dans `logisphere/docs/openapi.yaml` ; sinon demander/faire le contrat
   (skill `api-contract`) avant de coder l'écran.
3. Régénérer le client API, écrire les hooks dans `api.ts`.
4. Écrire schéma zod, pages, composants, traductions fr/ar/en.
5. Ajouter la route avec ses gardes et l'entrée de menu (visible seulement pour les rôles autorisés).
6. Tests : composant (états chargement/erreur/vide, validation), un parcours Playwright pour le chemin principal.
7. Vérifier en arabe (RTL) et sur mobile (largeur 375 px).

## Checklist

- [ ] Gardes de rôle + gestion 401 (re-login), 403, 404, 409, 422, 429 et quota.
- [ ] Aucun texte en dur ; fr/ar/en présents ; rendu RTL vérifié.
- [ ] `tsc --noEmit`, lint, tests verts.
- [ ] Pas de `any`, pas de secret ni de clé dans le code front.
