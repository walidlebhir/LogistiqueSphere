import { useMutation, useQueryClient } from '@tanstack/react-query'
import { toast } from '@/stores/toastStore'
import { errorMessage } from './errorMessage'
import i18n from '@/i18n'

/**
 * useMutation avec la gestion d'erreurs commune à toute l'application :
 * - 409 STALE_VERSION : les données concernées sont rechargées (verrou optimiste, RG-TR-42) ;
 * - erreurs : toast traduit + référence support (X-Correlation-Id), sauf `silentErrors`
 *   (le formulaire affiche alors lui-même l'erreur) ;
 * - succès : invalidation des clés données et toast optionnel.
 *
 * @param {{mutationFn: Function, invalidate?: any[][], successMessage?: (data:any, vars:any)=>string,
 *          onSuccess?: Function, silentErrors?: boolean}} options
 */
export function useApiMutation({ mutationFn, invalidate = [], successMessage, onSuccess, silentErrors = false }) {
  const queryClient = useQueryClient()
  const refresh = () => Promise.all(invalidate.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
  return useMutation({
    mutationFn,
    onSuccess: async (data, vars) => {
      await refresh()
      if (successMessage) toast.success(successMessage(data, vars))
      onSuccess?.(data, vars)
    },
    onError: (error) => {
      if (error?.code === 'STALE_VERSION') refresh()
      // Erreurs de champ : affichées sous les champs par le formulaire.
      const fieldErrors = error?.code === 'VALIDATION_ERROR' && Object.keys(error.errors ?? {}).length > 0
      if (!silentErrors && !fieldErrors) {
        toast.error(
          errorMessage(error),
          error?.correlationId ? i18n.t('common.supportRef', { id: error.correlationId.slice(0, 8) }) : undefined,
        )
      }
    },
  })
}
