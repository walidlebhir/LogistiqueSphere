/** Date locale AAAA-MM-JJ décalée de `offset` jours (période par défaut : 30 derniers jours, comme le serveur). */
export const localDate = (offset = 0) => new Date(Date.now() + offset * 86_400_000).toLocaleDateString('sv-SE')

/** Période par défaut des écrans de pilotage : les 30 derniers jours, aujourd'hui inclus. */
export const defaultPeriod = () => ({ from: localDate(-29), to: localDate(0) })
