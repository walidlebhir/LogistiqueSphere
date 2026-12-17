---
name: securite-authentification
description: Sécurité et authentification forte du backend logisphere — Spring Security (chaînes de filtres), JWT d'accès et jetons de rafraîchissement, MFA TOTP obligatoire pour ADMIN/ACCOUNTANT, RBAC par tenant, API interne Odoo, mots de passe, verrouillage, limitation de débit, secrets, CORS, en-têtes, audit. À utiliser pour tout endpoint, rôle, flux de connexion ou revue de sécurité.
---

# Sécurité et authentification forte

Références : RG-TR-03, 04, 05, 13, 60, 62 (`00_regles_transverses.md`), `ARCHITECTURE.md` §8,
`identity/config/SecurityConfiguration.java`, `JwtConfiguration.java`, `InternalApiKeyFilter.java`, `IdentityService.java`.

## Ce qui existe (à respecter)

- Deux chaînes **sans état** : `/internal/**` (clé `X-Internal-Api-Key`, comparaison en temps constant) et le reste (JWT).
- JWT d'accès HS256, 15 min, `sub` = id utilisateur, émetteur vérifié ; **ni tenant ni rôle dans le jeton** :
  relus en base à chaque requête (révocation immédiate).
- Rafraîchissement opaque 30 j, stocké en **SHA-256**, rotation à chaque usage, réutilisation ⇒ révocation de toutes les sessions.
- BCrypt coût 12, 10–72 octets, lettre + chiffre ; verrouillage 15 min après 5 échecs ; message identique email inconnu / mauvais mot de passe ; hachage factice pour un temps constant.

## Écarts connus à traiter (ARCHITECTURE §7 + constats)

| Écart | Action |
|---|---|
| Pas de MFA (RG-TR-04) | §2 ci-dessous |
| Pas de limitation de débit sur `/auth/login` | §4 |
| Lien d'activation écrit dans les logs | remplacer `LoggingActivationLinkSender` par un envoi email via outbox avant prod |
| Pas de « mot de passe oublié » | jeton `PASSWORD_RESET` (one_time_token, 30 min, usage unique, haché), révoquer les refresh tokens au changement |
| `application.yaml` contient des **valeurs par défaut** pour `JWT_SECRET`, `INTERNAL_API_KEY` et le mot de passe DB | supprimer les défauts (`${JWT_SECRET}` sans `:`), garder la validation ≥ 32 octets au démarrage, faire tourner ces secrets s'ils ont été commités |

## 1. Autorisation (RBAC par tenant)

Rôles employé : `ADMIN`, `SALES`, `DISPATCHER`, `AGENT`, `ACCOUNTANT`, `FLEET_MANAGER`, `DRIVER`.
Client : `INDIVIDUAL` / `BUSINESS` avec `org_role` `OWNER` / `MEMBER`. Interne LogiFlow : via Odoo + `/internal/**`.

- Le contrôle est **dans le service** (RG-TR-13), pas seulement dans le front ni dans `SecurityConfiguration` :
  ```java
  EmployeeView me = tenants.requireRole(userId, tenantId, Role.ADMIN, Role.FLEET_MANAGER);
  ```
  non-membre → 404 ; membre sans rôle → 403 ; employé `DISABLED` → 404.
- Matrice rôle × action : la tirer des fichiers `04_…` à `11_…` de `extension/specifications/` et la garder dans
  un seul endroit (enum `Permission` ou méthode `Role.can(Action)`), testée par un test paramétré.
- Règles objet : chauffeur = **uniquement ses missions affectées** ; agent = colis de **son site** ;
  partenaire = **ses segments** ; client B2B `MEMBER` = réservations de son organisation.
- `SecurityConfiguration` : tout est `authenticated()` par défaut ; ajouter un endpoint public = ligne explicite
  `permitAll()` + justification en revue.

## 2. MFA (TOTP RFC 6238) — obligatoire ADMIN, ACCOUNTANT et rôles internes

Conception adaptée au JWT sans état existant :

1. **Enrôlement** `POST /api/v1/auth/mfa/setup` (JWT) : générer un secret 160 bits (`SecureRandom`), le stocker
   **chiffré** (AES-GCM, clé `MFA_ENCRYPTION_KEY` en variable d'environnement), renvoyer l'URI `otpauth://` (QR côté front).
   `POST /auth/mfa/confirm {code}` active la MFA et renvoie 10 **codes de secours** (stockés hachés, usage unique).
2. **Connexion** : si l'utilisateur a la MFA (ou un rôle qui l'exige), `POST /auth/login` ne renvoie **pas** les jetons
   mais `{ mfaRequired: true, challengeToken }` (opaque, haché en base, 5 min, purpose `MFA_CHALLENGE`).
   `POST /auth/mfa/verify {challengeToken, code}` → jetons, JWT avec claim `amr: ["pwd","otp"]`.
3. Vérification TOTP : pas de 30 s, fenêtre ±1, **anti-rejeu** (mémoriser le dernier pas utilisé), 5 essais max
   par challenge puis verrouillage comme pour le mot de passe.
4. **Application** : dans `requireRole`, si le rôle demandé est `ADMIN` ou `ACCOUNTANT` et que le JWT n'a pas `otp`
   dans `amr` → 403 `mfa_required` (le front redirige vers l'enrôlement). Les comptes déjà ADMIN sans MFA :
   période de grâce configurable, puis blocage.
5. Désactivation / réinitialisation MFA : réauthentification + code, audit, notification email.
6. Migration : colonnes `mfa_secret_enc`, `mfa_enabled_at`, `mfa_last_step` sur `identity.app_user`, table
   `identity.mfa_recovery_code`, ajout de `MFA_CHALLENGE` au `CHECK` de `one_time_token.purpose`.

## 3. Jetons

- Garder `sub`, `iss`, `exp`, `iat`, `jti`, `amr`. Ne jamais mettre de données personnelles ni de rôle de tenant.
- HS256 convient tant que **seul** logisphere vérifie les jetons ; passer à RS256/EdDSA (clé publique JWKS) si un
  autre service doit les vérifier.
- Front web : préférer un refresh token en cookie `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`
  (évolution à prévoir) ; à défaut, jamais en `localStorage`.
- Logout : révoquer le refresh courant ; « déconnecter partout » : révoquer tous.
- Changement de mot de passe / de rôle sensible / désactivation : révoquer les refresh tokens.

## 4. Protection des points d'entrée

- **Limitation de débit** : `/auth/login`, `/auth/mfa/verify`, `/auth/refresh`, inscription, suivi invité :
  par IP et par identifiant (Bucket4j en mémoire pour une instance, Redis ou passerelle/Nginx pour plusieurs). Réponse 429 + `Retry-After`.
- **CORS** : liste explicite des origines des apps React (Marketplace, Business) par profil ; jamais `*` avec identifiants.
- **CSRF** : désactivé car sans état et sans cookie ; à **réactiver** pour les routes qui lisent un cookie de refresh.
- En-têtes : HSTS (derrière TLS), `X-Content-Type-Options`, `Referrer-Policy`, `frame-ancestors 'none'`.
- Validation : Jakarta Validation sur tous les DTO ; tailles max ; aucune requête SQL concaténée.
- Erreurs : `ProblemDetail` sans pile ni détail SQL (`ApiExceptionHandler`).
- Swagger UI (`/swagger-ui/**`) : public en dev seulement ; désactiver ou protéger en prod (`springdoc.swagger-ui.enabled=false`).
- Actuator : seulement `health` et `info` exposés publiquement.

## 5. Secrets et données sensibles

- Secrets uniquement par variables d'environnement / coffre ; `.env` jamais commité (déjà dans `.gitignore`).
- Pas de jeton, mot de passe, code OTP, IBAN ni donnée de carte dans les logs. Masquer email/téléphone dans les logs.
- Documents : stockage objet privé, URL signées 15 min, contrôle du type MIME réel et taille (RG-TR-62).
- Jeton de suivi invité : ≥ 128 bits aléatoires, non devinable, lecture seule, sans données privées.

## 6. Audit (RG-TR-60)

Écrire `audit_event` (ajout seul) pour : connexion réussie/échouée, verrouillage, MFA activée/désactivée,
changement de rôle, invitation, désactivation, modification de tarif, acceptation/refus, annulation, remboursement,
affectation, POD, export, accès support. Champs : acteur, tenant, action, cible, horodatage, IP, correlation_id.

## Checklist de revue sécurité

- [ ] Nouvel endpoint : authentifié par défaut ; `requireRole` dans le service ; test 401 / 403 / 404 cross-tenant.
- [ ] Aucun secret par défaut dans `application.yaml` ; démarrage refusé si absent.
- [ ] Rôles ADMIN/ACCOUNTANT protégés par MFA (`amr` contient `otp`).
- [ ] Limitation de débit sur les endpoints d'authentification.
- [ ] Aucune donnée sensible dans logs, JWT, messages d'erreur.
- [ ] Événements d'audit écrits pour les actions sensibles.
- [ ] Lancer `/security-review` sur la branche avant fusion.
