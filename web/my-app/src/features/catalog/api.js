import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useLocation, useNavigate } from 'react-router'
import { catalogApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { isActiveBusinessCustomer, useAuthStore } from '@/stores/authStore'
import { toast } from '@/stores/toastStore'
import i18n from '@/i18n'

/**
 * Marketplace publique (MarketplaceCatalogController) : accessible sans compte (visiteur, spec 01),
 * au client particulier (spec 02) et au client professionnel (spec 03).
 */
export const useCatalogSearch = (params) =>
  useQuery({ queryKey: keys.catalog(params), queryFn: () => catalogApi.search(params), placeholderData: keepPreviousData })

export const useCatalogCarrier = (carrierId) =>
  useQuery({ queryKey: keys.catalogCarrier(carrierId), queryFn: () => catalogApi.carrier(carrierId), enabled: !!carrierId })

/** Clé de la sélection en cours, reprise par le futur parcours de réservation. */
export const CHOSEN_CARRIER_KEY = 'ls.chosenCarrier'

/** Sélection mémorisée (transporteur, offre éventuelle, critères de recherche), ou null. */
export function readChosenCarrier() {
  try {
    return JSON.parse(sessionStorage.getItem(CHOSEN_CARRIER_KEY) ?? 'null')
  } catch {
    return null
  }
}

/**
 * Bouton « Choisir » : point d'entrée de la réservation, prêt à brancher.
 * - mémorise le transporteur (et l'offre) choisis avec les critères de recherche (US-VIS-04 CA1 : restaurés après connexion) ;
 * - visiteur non connecté → connexion, puis retour sur la fiche ;
 * - client professionnel connecté → ses expéditions : le transporteur (et l'offre) sont présélectionnés dans le
 *   comparateur de prix à la réservation d'une demande (US-B2B-04 CA3, US-CLI-07) ;
 * - autre compte connecté (employé d'un transporteur) → simple confirmation : la réservation est réservée aux clients.
 */
export function useChooseCarrier() {
  const navigate = useNavigate()
  const location = useLocation()
  const signedIn = useAuthStore((s) => !!(s.accessToken || s.refreshToken))
  const business = useAuthStore((s) => isActiveBusinessCustomer(s.customer))
  return (carrier, offer = null) => {
    const criteria = Object.fromEntries(new URLSearchParams(location.search))
    sessionStorage.setItem(CHOSEN_CARRIER_KEY, JSON.stringify({
      carrierId: carrier.id, displayName: carrier.displayName, offerId: offer?.id ?? null, offerName: offer?.name ?? null,
      criteria, chosenAt: new Date().toISOString(),
    }))
    if (!signedIn) {
      toast.success(i18n.t('catalog.choose.loginFirst'))
      navigate('/login', { state: { from: `${location.pathname}${location.search}` } })
      return
    }
    if (business) {
      navigate('/pro/shipments')
      return
    }
    toast.success(i18n.t('catalog.choose.done', { name: carrier.displayName }))
  }
}
