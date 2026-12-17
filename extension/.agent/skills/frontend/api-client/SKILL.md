---
name: api-client
description: Générer et utiliser le client TypeScript de l'API logisphere depuis le contrat OpenAPI, et gérer l'authentification côté front (JWT d'accès en mémoire, rafraîchissement avec rotation, MFA, déconnexion), les erreurs ProblemDetail, l'Idempotency-Key et le correlation id. À utiliser pour brancher une app React/React Native sur le backend ou modifier la couche d'appels.
---

# Client API et authentification côté front

Backend : `http://localhost:8081` en dev, contrat `GET /v3/api-docs` (versionné dans `logisphere/docs/openapi.yaml`).
Authentification : `ARCHITECTURE.md` §8 (login → `accessToken` 15 min + `refreshToken` opaque 30 j à rotation).

## Génération (jamais de types écrits à la main)

```bash
# packages/api-client
npx openapi-typescript ../../../logisphere/docs/openapi.yaml -o src/schema.d.ts
```
Puis un client typé (`openapi-fetch`) partagé par Marketplace, Business et Driver :

```ts
import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './schema';

export const api = createClient<paths>({ baseUrl: import.meta.env.VITE_API_URL });
```

Régénérer à chaque changement de contrat ; la CI vérifie que `schema.d.ts` est à jour (skill `ci-pipeline`).

## Middleware obligatoire

1. **Authorization** : `Bearer <accessToken>` depuis un store **en mémoire** (pas `localStorage`).
2. **X-Correlation-Id** : UUID par requête (RG-TR-44), affiché dans le message d'erreur pour le support.
3. **Accept-Language** : langue courante (`fr`, `ar`, `en`).
4. **401** : une seule tentative de `POST /auth/refresh` **mutualisée** (une promesse partagée pour toutes les
   requêtes en vol, sinon deux refresh concurrents utilisent le même jeton ⇒ le serveur révoque toutes les sessions),
   puis rejouer la requête ; si le refresh échoue → vider la session et rediriger vers la connexion.
5. **Erreurs** : convertir le `ProblemDetail` en `ApiError { status, code, detail, errors, correlationId }` ;
   l'UI traduit `code` (clé i18n `errors.<code>`) et n'affiche `detail` qu'en repli.

## Stockage des jetons

| Plateforme | Access token | Refresh token |
|---|---|---|
| Web | mémoire | idéal : cookie `HttpOnly; Secure; SameSite=Strict` posé par le backend (évolution à demander) ; en attendant : mémoire + `sessionStorage`, **jamais** `localStorage` |
| React Native | mémoire | `expo-secure-store` / `react-native-keychain` (Keychain iOS / Keystore Android) |

Déconnexion : `POST /auth/logout` avec le refresh token, puis vider stores et cache TanStack Query.

## MFA (quand le backend la fournit — skill `securite-authentification` §2)

- `login` peut renvoyer `{ mfaRequired: true, challengeToken }` → écran de saisie du code à 6 chiffres
  (`inputMode="numeric"`, `autocomplete="one-time-code"`) → `POST /auth/mfa/verify`.
- Erreur `MFA_REQUIRED` sur une action ADMIN/ACCOUNTANT → rediriger vers l'enrôlement (QR `otpauth://` + codes de secours à télécharger).

## Idempotence et concurrence

- `Idempotency-Key` : créé une fois par intention utilisateur, conservé dans l'état du formulaire, réutilisé lors des nouveaux essais.
- `version` : renvoyée telle que lue ; sur 409 invalider la requête TanStack Query et afficher l'état à jour.

## Hooks TanStack Query

```ts
export const vehicleKeys = { all: (t: string) => ['tenant', t, 'vehicles'] as const };

export function useVehicles(tenantId: string) {
  return useQuery({
    queryKey: vehicleKeys.all(tenantId),
    queryFn: async () => unwrap(await api.GET('/api/v1/tenants/{tenantId}/vehicles', { params: { path: { tenantId } } })),
  });
}
```
- Clés de cache **préfixées par le tenant** : changer de tenant = `queryClient.removeQueries({ queryKey: ['tenant'] })`.
- Pas de retry automatique sur 4xx ; retry limité sur réseau/5xx pour les GET seulement.

## Checklist

- [ ] Client régénéré depuis le contrat, aucun type d'API écrit à la main.
- [ ] Refresh mutualisé testé (deux requêtes 401 simultanées → un seul refresh).
- [ ] Aucun jeton dans `localStorage`, les logs ou les URLs.
- [ ] Erreurs traduites par `code`, correlation id visible.
- [ ] `VITE_API_URL` par environnement, aucune clé secrète dans le bundle.
