/**
 * Lecture centralisée des variables d'environnement Vite.
 * Aucune clé secrète ne doit se trouver ici : tout ce qui commence par VITE_ est public dans le bundle.
 */
export const env = {
  apiUrl: import.meta.env.VITE_API_URL ?? 'http://localhost:8081',
  useMock: String(import.meta.env.VITE_USE_MOCK ?? 'true') === 'true',
}
