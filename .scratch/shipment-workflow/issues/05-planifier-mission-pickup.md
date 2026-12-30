# 05: Créer une mission de collecte liée au colis

**What to build:** Le dispatcher habilité planifie une mission PICKUP pour une expédition affectée à son agence, reliée au segment de transport direct et au colis attendu.

**Blocked by:** 03 — Affecter manuellement une agence

**Status:** needs-triage

- [x] Depuis la file Business d'une expédition admissible et rattachée, une mission PICKUP peut être créée avec date et créneau optionnel.
- [x] La mission contient le segment direct du transporteur responsable et le colis attendu ; le segment n'est pas dupliqué lors de reprises de planification.
- [x] Les références expédition, segment, agence et colis sont contrôlées ; une ressource d'un autre tenant ou périmètre est introuvable.
- [x] Une mission PICKUP active par colis au maximum, même en cas de requêtes concurrentes ; l'opération en conflit échoue sans effet supplémentaire.
- [x] La collecte quitte automatiquement la file à planifier après création réussie ; aucune mission n'est créée pour un colis déjà collecté.
- [ ] Les missions autonomes existantes restent compatibles ; utiliser les frontières publiques Modulith et mettre à jour API, UI et tests d'intégration RED/GREEN.

### 2026-12-29 - Implementation et verification

- Implementation REST, planification versionnee, segment ROAD direct reutilise, colis lie, verrou shipment et controle de mission active ; tests de concurrence PostgreSQL valides.
- Suite PostgreSQL tickets 01-07 : 23 tests REST reussis, 6 architecture ; lint/build/i18n et smoke mock reussis. Verification navigateur desktop/mobile/RTL et Docker CI restent a effectuer.
