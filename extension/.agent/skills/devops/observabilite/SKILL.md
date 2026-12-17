---
name: observabilite
description: Rendre logisphere observable et exploitable — correlation_id propagé (RG-TR-44), logs structurés JSON sans données personnelles, MDC tenant/utilisateur, Actuator (health, readiness, métriques Prometheus), métriques métier (outbox DEAD, échecs de login, quotas), traces OpenTelemetry et alertes. À utiliser pour ajouter des logs/métriques, diagnostiquer un incident ou préparer l'exploitation.
---

# Observabilité

Existant : `spring-boot-starter-actuator` (health/info publics). Règles : RG-TR-44 (correlation_id propagé vers Odoo,
PSP, partenaires), RG-TR-60 (audit), RG-TR-63/64 (minimisation des données personnelles).

## 1. correlation_id

- Filtre servlet de priorité haute : lit `X-Correlation-Id` (valide si ≤ 64 caractères `[A-Za-z0-9-]`) sinon
  génère un UUID ; le met dans le MDC (`correlationId`) et dans l'en-tête de réponse.
- Propagation : en-tête sur tous les appels sortants (client HTTP intercepteur), colonne `correlation_id`
  sur outbox/inbox, champ dans `audit_event`, et dans les `ProblemDetail` (propriété `correlationId`).
- Écouteurs asynchrones (`@ApplicationModuleListener`) : recopier le correlation id dans l'événement ou utiliser la
  propagation de contexte de Micrometer (`ContextPropagatingTaskDecorator`).

## 2. Logs

- Format JSON en prod (`logging.structured.format.console=ecs` ou `logstash`, supporté par Spring Boot) ; texte en dev.
- MDC : `correlationId`, `tenantId`, `userId` (identifiants seulement).
- **Interdit dans les logs** : mots de passe, jetons (JWT, refresh, activation, OTP), clés API, IBAN, numéro de carte,
  adresse complète, téléphone/email en clair (masquer `a***@domaine.ma`).
- Niveaux : `ERROR` = action requise ; `WARN` = anomalie récupérée (retry outbox) ; `INFO` = événements métier clés
  (réservation confirmée, tenant approuvé) ; `DEBUG` désactivé en prod.
- Une exception est journalisée **une seule fois** (dans `ApiExceptionHandler` pour les 5xx), pas à chaque couche.

## 3. Santé et métriques

- `management.endpoints.web.exposure.include=health,info,prometheus` ; `prometheus` accessible seulement depuis le
  réseau interne ; ajouter `micrometer-registry-prometheus`.
- Sondes : `management.endpoint.health.probes.enabled=true` → `/actuator/health/liveness` et `/readiness`.
- Indicateur de santé personnalisé : âge du plus ancien événement d'outbox `PENDING` (dégradé si > 15 min).
- Métriques métier (Micrometer `Counter`/`Gauge`, tags à faible cardinalité — **jamais** `tenantId` ou `userId` en tag) :

| Métrique | Alerte |
|---|---|
| `logisphere.outbox.pending` / `.dead` | DEAD > 0, pending croissant 15 min |
| `logisphere.auth.login.failures` | pic anormal (attaque) |
| `logisphere.auth.account.locked` | pic |
| `logisphere.booking.created` / `.rejected` | chute brutale |
| `logisphere.webhook.psp.invalid_signature` | > 0 |
| `logisphere.quota.exceeded` (tag `metric`) | information commerciale |
| `http.server.requests` (5xx, p95) | 5xx > 1 %, p95 > 1 s |
| `hikaricp.connections.pending` | > 0 durable |

## 4. Traces

- Micrometer Tracing + exportateur OpenTelemetry (OTLP) vers le collecteur choisi ; échantillonnage 10 % en prod.
- Le trace id peut servir de correlation id interne, mais garder `X-Correlation-Id` pour les partenaires.

## 5. Diagnostic d'un incident

1. Récupérer le `correlationId` (message d'erreur affiché au client, logs du front).
2. Filtrer les logs sur cet id ; suivre outbox/inbox et appels PSP/Odoo.
3. Vérifier `flyway_schema_history`, `/actuator/health`, métriques pool et outbox.
4. Consigner la cause et l'action dans le ticket ; ajouter une alerte ou un test pour éviter la récidive.

## Checklist

- [ ] Correlation id présent dans réponse, logs, outbox, audit et appels sortants.
- [ ] Aucune donnée personnelle ou secret dans les logs (revue + test).
- [ ] Métriques métier sans tag à forte cardinalité.
- [ ] Alertes outbox DEAD, 5xx et échecs de login configurées.
