import { useQuery } from '@tanstack/react-query'
import { offersApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/**
 * Offres du transporteur et grilles tarifaires (modules marketplace et pricing, spec 05 US-COM-03 / 04 / 06).
 * Rôles : ADMIN et SALES. Toute écriture porte la version lue (409 STALE_VERSION → rechargement automatique).
 */
export const SERVICE_TYPES = ['EXPRESS', 'STANDARD', 'PICKUP', 'RELAY', 'FREIGHT', 'SPECIALIZED']
export const TRANSPORT_MODES = ['ROAD', 'AIR', 'SEA']
export const SCOPES = ['NATIONAL', 'INTERNATIONAL']
export const ACCEPTANCE_MODES = ['MANUAL', 'AUTO']

export const useOffers = (tenantId) => useQuery({ queryKey: keys.offers(tenantId), queryFn: () => offersApi.list(tenantId) })

export const useSaveOffer = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ id, ...body }) => (id ? offersApi.update(tenantId, id, body) : offersApi.create(tenantId, body)),
    invalidate: [keys.offers(tenantId)],
    successMessage: (o) => i18n.t('offers.saved', { name: o.name }),
    onSuccess,
    silentErrors: true,
  })

export const useOfferTransition = (tenantId) =>
  useApiMutation({
    mutationFn: ({ offer, action }) => offersApi.transition(tenantId, offer, action),
    invalidate: [keys.offers(tenantId)],
    successMessage: (o, { action }) => i18n.t(`offers.done.${action}`, { name: o.name }),
    silentErrors: true,
  })

export const useRateCards = (tenantId, offerId) =>
  useQuery({ queryKey: keys.rateCards(tenantId, offerId), queryFn: () => offersApi.rateCards(tenantId, offerId), enabled: !!offerId })

export const useCreateRateCard = (tenantId, offerId, onSuccess) =>
  useApiMutation({
    mutationFn: (body) => offersApi.createRateCard(tenantId, offerId, body),
    invalidate: [keys.rateCards(tenantId, offerId)],
    successMessage: () => i18n.t('offers.cards.created'),
    onSuccess,
    silentErrors: true,
  })

export const useCloseRateCard = (tenantId, offerId) =>
  useApiMutation({
    mutationFn: ({ card, lastDay }) => offersApi.closeRateCard(tenantId, offerId, card.id, lastDay),
    invalidate: [keys.rateCards(tenantId, offerId)],
    successMessage: () => i18n.t('offers.cards.closed'),
  })

export const useDeleteRateCard = (tenantId, offerId) =>
  useApiMutation({
    mutationFn: (card) => offersApi.deleteRateCard(tenantId, offerId, card.id),
    invalidate: [keys.rateCards(tenantId, offerId)],
    successMessage: () => i18n.t('offers.cards.deleted'),
  })

/** Simulateur : rien n'est enregistré, l'erreur (hors zone, aucune grille…) est affichée dans le panneau. */
export const useSimulate = (tenantId, offerId) =>
  useApiMutation({ mutationFn: (body) => offersApi.simulate(tenantId, offerId, body), silentErrors: true })
