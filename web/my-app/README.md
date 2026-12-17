# LogiSphere Web (React)

Site vitrine du SaaS **LogiSphere** + espace **Business** de l'entreprise de transport, branché sur le
backend Spring `logisphere` (contrat `logisphere/docs/openapi.yaml`).

Maquettes : `extension/design` (01_accueil, 03_admin_transporteur, 04_dispatcher).
Spécifications : `extension/specifications`. Skills suivis : `extension/skills/frontend` (ui-feature, api-client, i18n-rtl).

## Démarrer

```bash
npm install
npm run dev          # http://localhost:5173
```

Deux modes, choisis dans `.env.development` (ou `.env.local`, prioritaire) :

| Mode | Réglage | Usage |
|---|---|---|
| Backend réel | `VITE_USE_MOCK=false`, `VITE_API_URL=http://localhost:8081` | lancer d'abord le backend avec le profil `dev` |
| Démo sans backend | `VITE_USE_MOCK=true` | API simulée dans le navigateur, mêmes chemins, codes d'erreur et règles de rôles |

Comptes du profil dev (mot de passe `motdepasse42`) : `admin@atlas.test`, `dispatch@atlas.test`, `flotte@atlas.test`,
`agent@atlas.test`, `chauffeur1@atlas.test` (le mode démo ajoute `compta@` et `commercial@`).

Pages publiques : `/` (vitrine), `/login`, `/inscription` (inscription d'un transporteur), `/activation?token=…` (compte invité).
Après connexion : `/espaces` (choix de l'entreprise / acceptation d'invitation) puis `/t/<tenantId>/…`.

Autres scripts : `npm run build`, `npm run preview`, `npm run lint` (oxlint), `npm run i18n:check`.

## Fonctionnalités par écran et droits

| Écran | Lecture | Création / configuration |
|---|---|---|
| Tableau de bord | tous (adapté au rôle) | — |
| Missions (`missions`) | DISPATCHER, FLEET_MANAGER | DISPATCHER : créer, replanifier, affecter (acceptation directe ou proposée), annuler, historique |
| Dispatch (`dispatch`) | DISPATCHER, FLEET_MANAGER | DISPATCHER : missions à affecter, planning, incidents ouverts |
| Incidents | tous (le chauffeur voit les siens) | signaler : DISPATCHER, AGENT, FLEET_MANAGER, DRIVER · escalader : DISPATCHER · résoudre : DISPATCHER, FLEET_MANAGER (pannes et accidents) |
| Flotte (`fleet`) | FLEET_MANAGER, DISPATCHER | FLEET_MANAGER : créer, modifier, maintenance, hors service (motif), remise en service, archivage, échéances |
| Chauffeurs (`drivers`) | FLEET_MANAGER, DISPATCHER | FLEET_MANAGER : dossier (permis, catégories, compétences), véhicule habituel, permis à renouveler |
| Hubs et agences (`sites`) | tous | ADMIN : ouvrir une agence ou un hub, fermer |
| Vitrine marketplace | tous | SALES : profil, horaires · ADMIN : publication / masquage, zones de couverture |
| Équipe et rôles (`team`) | ADMIN | inviter, changer rôle et agence, désactiver / réactiver |
| Abonnement | ACCOUNTANT | quotas consommés |
| Journal d'audit | ADMIN | — |
| Paramètres | ADMIN | devise, fuseau, langue, acceptation auto ; resoumission du dossier refusé |
| Ma journée (`my-day`) | DRIVER uniquement | prise / fin de service, accepter / refuser / démarrer / terminer / échec, signaler un incident |
| Mon compte (`account`) | tous | profil et mot de passe |

L'ADMIN a tous les droits sauf « Ma journée » (le backend exige une fiche chauffeur). Masquer un bouton n'est
qu'un confort : chaque route est gardée (`RequirePermission` → page « accès refusé ») et le serveur reste seul juge.

## Organisation

```text
src/
  api/
    http.js              axios : Bearer, X-Correlation-Id, Accept-Language, refresh mutualisé sur 401
    errors.js            ProblemDetail → ApiError { status, code, detail, errors, extra, correlationId }
    endpoints/index.js   tous les services REST alignés sur l'OpenAPI (auth, tenant, carrier, vehicles, drivers, dispatch…)
    mock/                API simulée (VITE_USE_MOCK=true) qui applique les mêmes règles que le backend
    queryClient.js       TanStack Query + clés de cache préfixées par le tenant
  lib/
    permissions.js       matrice des droits recopiée des contrôles du backend (TenantRoles)
    errorMessage.js      code d'erreur → message traduit (QUOTA_EXCEEDED, STALE_VERSION, LICENSE_EXPIRED…)
    useApiMutation.js    mutations : toasts, rechargement sur STALE_VERSION, erreurs de champ
    formErrors.js        400 VALIDATION_ERROR → erreurs sous les champs (react-hook-form)
  stores/                zustand : authStore (jetons en mémoire, appartenances), uiStore, toastStore
  routes/                routeur + gardes RequireAuth / RequireTenant / RequirePermission
  features/<domaine>/    pages + composants + api.js (hooks)
    auth, dashboard, missions, dispatch, incidents, fleet, drivers, sites, team,
    marketplace, subscription, audit, settings, driver (ma journée), landing, common
```

## Gestion des erreurs

- **401** : un seul refresh pour toutes les requêtes en attente ; échec → retour à `/login`.
- **403** : `FORBIDDEN` (rôle) ou `QUOTA_EXCEEDED` (avec la métrique et la limite dans le message).
- **400 VALIDATION_ERROR** : messages affichés sous les champs concernés.
- **409** : `STALE_VERSION` (verrou optimiste : données rechargées), `ASSIGNMENT_CONFLICT`, `PLATE_ALREADY_EXISTS`, `INVALID_TRANSITION`…
- **422** : règles métier (`LICENSE_EXPIRED`, `VEHICLE_NOT_ASSIGNABLE`, `REASON_REQUIRED`…) traduites en fr / ar / en.
- Réseau / 5xx : message générique + référence support (`X-Correlation-Id`).

## Règles appliquées

- Jeton d'accès en mémoire, refresh token en `sessionStorage` (jamais `localStorage`).
- Rôles lus depuis `GET /tenants/mine`, jamais depuis le JWT ; tenant explicite dans l'URL et dans chaque appel.
- Chaque écran gère chargement, erreur, vide et données. Aucun texte en dur : fr / ar / en avec mise en page RTL.

Les menus Offres, Clients, Suivi temps réel, Finance et Intégrations affichent « module en cours de développement »
en attendant leurs API côté backend.
