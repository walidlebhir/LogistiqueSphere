import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { carrierBookingsApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/**
 * File des demandes de réservation du transporteur (module booking, spec 05 US-COM-08) : rôles ADMIN et SALES.
 * Accepter attribue le numéro de suivi et crée l'expédition ; refuser (motif obligatoire) rend la demande au client.
 */
export const REJECTION_REASONS = ['ZONE_NOT_SERVED', 'CAPACITY', 'REFUSED_GOODS', 'OTHER']

export const useCarrierBookings = (tenantId, params) =>
  useQuery({
    queryKey: keys.carrierBookings(tenantId, params),
    queryFn: () => carrierBookingsApi.list(tenantId, params),
    placeholderData: keepPreviousData,
    // Échéances SLA : la file se rafraîchit d'elle-même.
    refetchInterval: 60_000,
  })

export const useAcceptBooking = (tenantId) =>
  useApiMutation({
    mutationFn: (b) => carrierBookingsApi.accept(tenantId, b),
    invalidate: [all.carrierBookings(tenantId), all.pickupPlanning(tenantId)],
    successMessage: (b) => i18n.t('bookings.accepted', { ref: b.reference, tracking: b.trackingNumber }),
  })

export const useAcceptBookings = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: (ids) => carrierBookingsApi.acceptAll(tenantId, ids),
    invalidate: [all.carrierBookings(tenantId), all.pickupPlanning(tenantId)],
    successMessage: (list) => i18n.t('bookings.acceptedMany', { count: list.length }),
    onSuccess,
  })

export const useRejectBooking = (tenantId, onSuccess) =>
  useApiMutation({
    mutationFn: ({ booking, reason, comment }) => carrierBookingsApi.reject(tenantId, booking, reason, comment),
    invalidate: [all.carrierBookings(tenantId), all.pickupPlanning(tenantId)],
    successMessage: (b) => i18n.t('bookings.rejected', { ref: b.reference }),
    onSuccess,
    silentErrors: true,
  })

/** Motif stocké « CODE » ou « CODE : commentaire » : le code est traduit, le commentaire affiché tel quel. */
export function rejectionLabel(t, raw) {
  const [code, ...rest] = String(raw).split(' : ')
  const label = t(`bookings.reason.${code}`, { defaultValue: code })
  return rest.length ? `${label} : ${rest.join(' : ')}` : label
}
