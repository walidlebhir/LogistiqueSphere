---
name: spec-to-plan
description: Transformer une spécification métier LogiFlow (fichier acteur de extension/specifications/) en plan technique découpé en tâches — règles RG-* concernées, impacts par module, migrations, contrat d'API, écrans, sécurité, tests et critères d'acceptation. À utiliser au démarrage de toute fonctionnalité, avant d'écrire du code.
---

# De la spécification au plan

Démarche Spec-Driven Development (`extension/specifications/README.md`) : chaque fichier acteur sert d'entrée
à `/specify → /plan → /tasks`. Sources : fichier acteur, `00_regles_transverses.md` (constitution),
`conception_bdd/conception_base_de_donnees.md`, `logisphere/docs/ARCHITECTURE.md`.

## Étapes

1. **Cadrer** : identifier l'acteur, la fonctionnalité (ID : `CLI-..`, `BUS-..`, `DRV-..`) et l'application
   (Marketplace, Business, Driver, Odoo). Recopier le texte de la spec concerné.
2. **Règles** : lister toutes les règles `RG-*` applicables (transverses + acteur). Marquer les points `[À CLARIFIER]`
   et les poser comme questions — ne pas inventer de règle.
3. **Données** : tables touchées (conception BDD), écarts avec les migrations existantes, nouvelles migrations.
4. **Modules** : modules Spring Modulith impactés et dépendances nécessaires — vérifier qu'aucun cycle n'apparaît
   (graphe ARCHITECTURE §3).
5. **Contrat API** : tableau endpoint / verbe / rôles / requête / réponse / erreurs (skill `api-contract`).
6. **États** : transitions ajoutées ou utilisées (skill `machine-etats`).
7. **Transverse** : isolation tenant (privé/partagé/public), sécurité (rôles, MFA), transactions et concurrence,
   idempotence, outbox vers Odoo/PSP, audit, notifications, quotas d'abonnement.
8. **Front** : écrans, rôles qui y accèdent, états, i18n, hors ligne pour le chauffeur.
9. **Tests** : critères d'acceptation en Given/When/Then, chacun relié à une règle.
10. **Tâches** : découper en tâches livrables indépendamment, dans l'ordre
    migration → entité + tests → service + tests → contrôleur + contrat → client API → écran → e2e → docs.

## Format du plan (`extension/plans/<ID>-<slug>.md`)

```markdown
# <ID> — <titre>
Acteur / application :
Spécification source : extension/specifications/<fichier>.md §…

## Règles
| ID | Règle | Impact technique |

## Questions ouvertes
- [À CLARIFIER] …

## Données et migrations
## Modules et dépendances
## Contrat d'API
| Méthode | URL | Rôles | Requête | Réponse | Erreurs |
## Machine à états
## Sécurité, isolation, transactions, idempotence, outbox, audit
## Interface (écrans, états, i18n)
## Critères d'acceptation
- Étant donné … quand … alors …   (RG-…)
## Tâches
1. [ ] …  (skill : flyway-migration)
```

## Règles

- Le plan cite les règles par leur ID ; aucune règle sans source.
- Une contradiction entre spec, conception BDD et code existant est signalée, pas tranchée en silence.
- Pas de code dans le plan au-delà de signatures et d'exemples de payload.
- Le plan est validé par l'utilisateur avant l'implémentation.
