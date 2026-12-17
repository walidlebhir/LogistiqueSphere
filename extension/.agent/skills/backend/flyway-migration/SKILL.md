---
name: flyway-migration
description: Écrire une migration Flyway PostgreSQL pour logisphere (nouveau fichier V<n>__..., schéma par module, contraintes CHECK/UNIQUE, index, tenant_id, version, RLS, expand/contract sans interruption). À utiliser pour toute création ou modification de table, colonne, contrainte, index ou politique RLS.
---

# Migration Flyway

Références : `ARCHITECTURE.md` §5, `src/main/resources/db/migration/` (V1 → V26 actuellement),
`conception_base_de_donnees.md` (tables, types, index, RLS), `application.yaml` (`ddl-auto: validate`).

## Règles non négociables

1. **Ne jamais modifier une migration déjà appliquée** (checksum Flyway). Toujours un nouveau fichier.
2. Nom : `V<n+1>__<module>_<action>.sql` (ex. `V27__fleet_vehicle_documents.sql`). Vérifier le dernier numéro
   avec `ls src/main/resources/db/migration | sort -V | tail -1`. Une migration = un sujet.
3. Chaque table est **dans le schéma de son module** (`fleet.vehicle`), jamais dans `public`.
   Un module ne modifie que son schéma (sauf la FK délibérée vers `tenant.tenant` / `identity.app_user`).
4. Hibernate est en `validate` : les entités doivent correspondre **exactement** (noms, types, nullabilité).
5. Commentaire SQL en tête : objet de la migration et règle métier (RG-…) qu'elle implémente.

## Conventions de types

| Donnée | Type SQL | Java |
|---|---|---|
| Identifiant | `UUID PRIMARY KEY` (généré par l'appli, UUIDv7) | `UUID` |
| Montant | `NUMERIC(14,2)` + `currency VARCHAR(3)` + `CHECK (currency ~ '^[A-Z]{3}$')` | `BigDecimal` / `Money` |
| Horodatage | `TIMESTAMPTZ` (UTC) | `Instant` |
| Date métier | `DATE` | `LocalDate` |
| Statut / enum | `VARCHAR(n)` + `CHECK (status IN (...))` identique à l'enum Java | `@Enumerated(STRING)` |
| Version optimiste | `version BIGINT NOT NULL` | `@Version Long` |
| Snapshot / liste | `JSONB` | `@JdbcTypeCode(SqlTypes.JSON)` |
| Codes ISO | `VARCHAR(2)` / `VARCHAR(3)` + `CHECK` | `String` validé par `IsoCodes` |
| Coordonnées | `NUMERIC(9,6)` lat/lon (choix actuel) | `GeoPoint` |

Nommer les contraintes : `pk_`, `fk_<table>_<cible>`, `uq_<table>_<colonnes>`, `ck_<table>_<règle>`, `ix_<table>_<colonnes>`.

## Modèle de table privée

```sql
-- Module fleet : documents des véhicules (assurance, visite technique). RG BUS-12, alertes J-30/J-7.
CREATE TABLE fleet.vehicle_document (
    id          UUID         PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenant.tenant (id),
    vehicle_id  UUID         NOT NULL REFERENCES fleet.vehicle (id),
    type        VARCHAR(20)  NOT NULL,
    expires_on  DATE         NOT NULL,
    storage_key VARCHAR(200) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    version     BIGINT       NOT NULL,
    CONSTRAINT ck_vehicle_document_type CHECK (type IN ('INSURANCE', 'TECHNICAL_INSPECTION', 'REGISTRATION'))
);
CREATE INDEX ix_vehicle_document_tenant_expiry ON fleet.vehicle_document (tenant_id, expires_on);
```

- Index commençant par `tenant_id` pour toutes les requêtes du tenant.
- Index **partiel** pour les invariants « un seul actif » et les files (`WHERE status IN (...)`).
- RLS sur les tables privées : voir skill `multi-tenant-isolation`.

## Modifier une table existante sans interruption (expand / contract)

1. **Expand** (release N) : ajouter la colonne **nullable** ou avec `DEFAULT` ; créer la nouvelle table ; le code
   écrit dans l'ancien **et** le nouveau.
2. **Backfill** : `UPDATE` par lots si volumineux (migration Java `V…__` ou job), jamais une table entière verrouillée longtemps.
3. **Contract** (release N+1) : `SET NOT NULL`, supprimer l'ancienne colonne une fois le code déployé.
- Index sur grosse table en prod : `CREATE INDEX CONCURRENTLY` dans une migration séparée, accompagnée d'un fichier de configuration
  de script `V<n>__<nom>.sql.conf` contenant `executeInTransaction=false` (vérifier la syntaxe dans la doc de la
  version Flyway utilisée).
- Renommer une colonne = ajouter + copier + supprimer (deux releases), pas `RENAME` direct si l'ancien code tourne encore.
- Modifier un `CHECK` d'enum : `DROP CONSTRAINT` puis `ADD CONSTRAINT` dans la même migration (cf. V26).

## Étapes

1. Lire la table dans `conception_base_de_donnees.md` ; noter les écarts volontaires dans `ARCHITECTURE.md` §6.
2. Écrire le fichier SQL (conventions ci-dessus).
3. Mettre à jour / créer l'entité JPA correspondante.
4. Lancer `./mvnw verify` (Testcontainers applique toutes les migrations sur une base vide puis Hibernate valide).
5. Sur la base de dev (`docker compose up -d logisphere-db`, port 5433) : `./mvnw spring-boot:run` et vérifier
   `select version, description, success from flyway_schema_history order by installed_rank desc limit 5;`
6. Mettre à jour ARCHITECTURE.md (§2 entités, §5 dernier numéro).

## Checklist

- [ ] Nouveau numéro unique, aucune ancienne migration modifiée.
- [ ] Schéma du module, contraintes nommées, `CHECK` alignés avec les enums Java.
- [ ] `tenant_id NOT NULL` + index si donnée privée.
- [ ] `version BIGINT NOT NULL` si agrégat concurrent.
- [ ] Migration compatible avec la version précédente du code (déploiement progressif).
- [ ] Aucune donnée de test ni secret dans une migration versionnée (données de dev : `db/dev-data` + profil `dev`).
