import { fieldMessage } from './errorMessage'

/** Renvoie une fonction `err(nom)` → message traduit de l'erreur du champ (client ou serveur). */
export const useFieldError = (formState) => (name) => {
  const e = name.split('.').reduce((acc, k) => acc?.[k], formState.errors)
  return fieldMessage(e?.message)
}
