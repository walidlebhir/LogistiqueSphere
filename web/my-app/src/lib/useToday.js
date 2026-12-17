import { useState } from 'react'

/** Date locale au format AAAA-MM-JJ (le backend attend des dates « métier » locales, pas UTC). */
export const localIsoDate = (offsetDays = 0) => new Date(Date.now() + offsetDays * 86_400_000).toLocaleDateString('sv-SE')

/** Date du jour figée au montage du composant (évite un appel impur à Date pendant le rendu). */
export const useToday = (offsetDays = 0) => useState(() => localIsoDate(offsetDays))[0]
