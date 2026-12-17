/**
 * Vérifie que fr, en et ar ont les mêmes clés (skill i18n-rtl : une clé manquante fait échouer la CI).
 * Les suffixes de pluriel (_zero, _one, _two, _few, _many, _other) sont ramenés à la clé de base.
 * Usage : npm run i18n:check
 */
import { readFileSync } from 'node:fs'

const load = (l) => JSON.parse(readFileSync(new URL(`../src/i18n/locales/${l}.json`, import.meta.url)))
const flatten = (obj, prefix = '') =>
  Object.entries(obj).flatMap(([k, v]) =>
    typeof v === 'object'
      ? flatten(v, `${prefix}${k}.`)
      : [`${prefix}${k}`.replace(/_(zero|one|two|few|many|other)$/, '')],
  )

const sets = Object.fromEntries(['fr', 'en', 'ar'].map((l) => [l, new Set(flatten(load(l)))]))
let missing = 0
for (const [lang, keys] of Object.entries(sets)) {
  for (const key of sets.fr) {
    if (!keys.has(key)) {
      missing++
      console.error(`[${lang}] clé manquante : ${key}`)
    }
  }
  for (const key of keys) {
    if (!sets.fr.has(key)) {
      missing++
      console.error(`[${lang}] clé en trop : ${key}`)
    }
  }
}
if (missing) process.exit(1)
console.log(`i18n OK : ${sets.fr.size} clés dans fr, en, ar`)
