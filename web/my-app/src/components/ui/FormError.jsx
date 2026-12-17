import { errorMessage } from '@/lib/errorMessage'

/**
 * Erreur globale d'un formulaire (règle métier 422, conflit 409, quota 403…).
 * Les erreurs de champ (400 VALIDATION_ERROR) sont déjà affichées sous les champs : rien ici.
 */
export function FormError({ error, className = '' }) {
  if (!error) return null
  if (error.code === 'VALIDATION_ERROR' && Object.keys(error.errors ?? {}).length) return null
  return (
    <p role="alert" className={`rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-red-700 ${className}`}>
      {errorMessage(error)}
    </p>
  )
}
