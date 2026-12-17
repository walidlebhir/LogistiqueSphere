---
name: i18n-rtl
description: Internationaliser les applications LogiFlow en français (défaut), arabe (RTL) et anglais — clés i18next, pluriels, formats de dates/montants/nombres, fuseaux horaires, mise en page RTL avec propriétés CSS logiques, messages d'erreur traduits par code. À utiliser pour tout texte, écran ou composant visible par l'utilisateur (web et mobile).
---

# Internationalisation fr / ar / en et RTL

Référence : RG-TR-06 (`00_regles_transverses.md`) — langues **fr (défaut), ar (RTL), en** ; dates stockées en UTC,
affichées dans le fuseau de l'utilisateur. Le tenant a `default_locale` (fr/ar/en) et `timezone`
(défaut `Africa/Casablanca`) — migration V26.

## Règles

1. **Aucun texte en dur** dans un composant : `t('fleet.vehicle.list.title')`.
2. Clés hiérarchiques `domaine.écran.élément`, en anglais technique ; fichiers par feature
   (`features/fleet/i18n/{fr,ar,en}.json`) + un fichier commun (`common`, `errors`, `status`).
3. Les trois langues sont livrées **ensemble** ; une clé manquante fait échouer la CI (script de comparaison des clés).
4. Pluriels via ICU/i18next (`count`) — l'arabe a 6 formes (`zero, one, two, few, many, other`) : les fournir.
5. Pas de concaténation de phrases (`t('a') + nom + t('b')`) : interpolation `t('booking.confirmed', { ref })`.
6. **Statuts métier** (`BookingStatus`, `ShipmentStatus`…) traduits via `status.<enum>.<VALEUR>` ; jamais afficher la valeur brute.
7. **Erreurs** : `errors.<code>` pour chaque `code` du ProblemDetail (`QUOTE_EXPIRED`, `QUOTA_EXCEEDED`, `MFA_REQUIRED`…) + repli générique.
8. Formats avec `Intl` et la locale courante (`fr-MA`, `ar-MA`, `en`) :
   - montants : `new Intl.NumberFormat(locale, { style: 'currency', currency }).format(amount)` ;
   - dates : `Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeStyle: 'short', timeZone })` ;
   - choisir explicitement les chiffres en arabe (`numberingSystem: 'latn'` ou `'arab'`) et s'y tenir partout.
9. Fuseau : celui de l'utilisateur, sinon celui du tenant ; un créneau de collecte est saisi dans le fuseau local et
   envoyé en UTC ISO-8601.
10. Langue choisie : préférence utilisateur (profil) > `default_locale` du tenant > navigateur > `fr`. Envoyée au backend
    par `Accept-Language` (notifications et documents dans la bonne langue).

## RTL

- `<html lang={lng} dir={lng === 'ar' ? 'rtl' : 'ltr'}>` mis à jour au changement de langue.
- CSS : **propriétés logiques** uniquement — `margin-inline-start`, `padding-inline-end`, `inset-inline-start`,
  `text-align: start` ; jamais `left/right` en dur. Tailwind : classes `ms-`, `me-`, `ps-`, `pe-`, `start-`, `end-`, variantes `rtl:`.
- Icônes directionnelles (flèches, « suivant ») inversées en RTL ; logos, graphiques, numéros de suivi, plaques,
  téléphones, codes-barres restent **LTR** (`dir="ltr"` / `<bdi>` sur la valeur).
- Tableaux, fil d'Ariane, pagination, étapes de parcours : vérifier l'ordre visuel en arabe.
- Police supportant l'arabe (ex. Noto Sans Arabic / IBM Plex Sans Arabic), interligne plus grand.
- React Native : `I18nManager.forceRTL` nécessite un redémarrage de l'app → proposer le changement de langue avec relance.

## Étapes pour un nouvel écran

1. Écrire les clés en `fr` (langue de référence) au fil du développement.
2. Ajouter `en` et `ar` (traductions relues par un locuteur ; marquer `"[À TRADUIRE]"` si en attente, bloqué en CI pour la prod).
3. Vérifier l'écran dans les trois langues, dont RTL, en desktop et mobile.
4. Test : rendu du composant en `ar` → `dir="rtl"` et aucun texte de clé brute (`fleet.`) visible.

## Checklist

- [ ] Clés identiques dans fr/ar/en (script CI).
- [ ] Aucune propriété CSS `left/right` physique dans le code de la feature.
- [ ] Montants, dates et nombres formatés via `Intl` avec devise et fuseau explicites.
- [ ] Statuts et codes d'erreur traduits.
