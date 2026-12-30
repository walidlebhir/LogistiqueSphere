# 04: Générer et télécharger l'étiquette PDF

**What to build:** Le client autorisé peut obtenir une étiquette PDF stable pour le colis d'une expédition confirmée admissible et le système reconnaît l'expédition comme prête à collecter.

**Blocked by:** 01 — Afficher les collectes à planifier

**Status:** needs-triage

- [x] Le PDF contient le numéro de suivi, le QR code et le code-barres identifiant réellement le même colis ; le document est lisible et téléchargeable.
- [x] Chaque nouvelle génération/reprise conserve l'identifiant unique du colis ; aucun colis ou numéro de suivi supplémentaire n'est créé.
- [x] Une étiquette réellement disponible déclenche CREATED → READY_FOR_PICKUP, conformément à la machine d'états ; aucun saut de statut sur échec de génération.
- [x] Les documents restent privés, avec droit de consultation objet par objet et lien temporaire/accès contrôlé ; l'adaptateur de stockage privé est validé au besoin avant l'implémentation, pas d'URL publique arbitraire.
- [x] Un acteur étranger à l'expédition ne peut télécharger l'étiquette ; l'UI indique clairement indisponibilité ou erreur sans divulgation.
- [ ] Tests : document et code identifiants, rejeu, contrôle d'accès, état de disponibilité, contrat et interface client.

### 2026-12-29 - Implementation et verification

- Generation PDF privee, identifiants stables, transition atomique apres rendu et controle objet par objet implementes. Test de contrat PDF et API PostgreSQL local valide, y compris rejeu et acces.
- Suite PostgreSQL tickets 01-07 : 23 tests REST reussis, 6 architecture. Lint/build/i18n et smoke mock PDF valides. Le scan physique de l etiquette et verification visuelle cliente restent a effectuer en environnement cible.
