import { useQuery } from '@tanstack/react-query'
import { b2bApi } from '@/api/endpoints'
import { useApiMutation } from '@/lib/useApiMutation'
import i18n from '@/i18n'

/**
 * Hooks de l'espace client professionnel (spec 03, module customer du backend).
 * Les clés de cache sont préfixées par « b2b » : la déconnexion vide tout le cache (queryClient.clear()).
 */
export const b2bKeys = {
  all: ['b2b'],
  organization: ['b2b', 'organization'],
  members: ['b2b', 'members'],
  recipients: (params) => ['b2b', 'recipients', params ?? {}],
  batches: (params) => ['b2b', 'batches', params ?? {}],
  requests: (params) => ['b2b', 'requests', params ?? {}],
  dashboard: (params) => ['b2b', 'dashboard', params ?? {}],
  cod: (params) => ['b2b', 'cod', params ?? {}],
  apiKeys: ['b2b', 'api-keys'],
  carriers: ['b2b', 'carriers'],
  offersFor: (requestId) => ['b2b', 'offers-for', requestId],
  bookings: (params) => ['b2b', 'bookings', params ?? {}],
}

// ---------------------------------------------------------------- Organisation et équipe (US-B2B-01 / 02)
export const useOrganization = () => useQuery({ queryKey: b2bKeys.organization, queryFn: b2bApi.organization })

export const useUpdateOrganization = (onSuccess) =>
  useApiMutation({
    mutationFn: b2bApi.updateOrganization,
    invalidate: [b2bKeys.organization],
    successMessage: () => i18n.t('pro.org.saved'),
    onSuccess,
    silentErrors: true,
  })

export const useMembers = () => useQuery({ queryKey: b2bKeys.members, queryFn: b2bApi.members })

export const useInviteMember = (onSuccess) =>
  useApiMutation({
    mutationFn: b2bApi.inviteMember,
    invalidate: [b2bKeys.members],
    successMessage: (m) => i18n.t('pro.team.invited', { email: m.email }),
    onSuccess,
    silentErrors: true,
  })

export const useChangeMemberRole = () =>
  useApiMutation({
    mutationFn: ({ member, role }) => b2bApi.changeMemberRole(member.customerId, role),
    invalidate: [b2bKeys.members],
    successMessage: (m) => i18n.t('pro.team.roleChanged', { name: m.fullName || m.email }),
  })

export const useRemoveMember = () =>
  useApiMutation({
    mutationFn: (member) => b2bApi.removeMember(member.customerId),
    invalidate: [b2bKeys.members],
    successMessage: (m) => i18n.t('pro.team.removed', { name: m.fullName || m.email }),
    silentErrors: true,
  })

// ---------------------------------------------------------------- Carnet de destinataires (US-B2B-03)
export const useRecipients = (params) =>
  useQuery({ queryKey: b2bKeys.recipients(params), queryFn: () => b2bApi.recipients(params), placeholderData: (p) => p })

export const useAddRecipient = (onSuccess) =>
  useApiMutation({
    mutationFn: b2bApi.addRecipient,
    invalidate: [['b2b', 'recipients']],
    successMessage: (r) => i18n.t('pro.recipients.added', { name: r.contactName }),
    onSuccess,
    silentErrors: true,
  })

export const useImportRecipients = (onSuccess) =>
  useApiMutation({ mutationFn: b2bApi.importRecipients, invalidate: [['b2b', 'recipients']], onSuccess, silentErrors: true })

export const useArchiveRecipient = () =>
  useApiMutation({
    mutationFn: (r) => b2bApi.archiveRecipient(r.id),
    invalidate: [['b2b', 'recipients']],
    successMessage: () => i18n.t('pro.recipients.archived'),
  })

// ---------------------------------------------------------------- Import d'expéditions (US-B2B-04)
export const useBatches = (params) =>
  useQuery({ queryKey: b2bKeys.batches(params), queryFn: () => b2bApi.batches(params), placeholderData: (p) => p })

export const useShipmentRequests = (params) =>
  useQuery({ queryKey: b2bKeys.requests(params), queryFn: () => b2bApi.shipmentRequests(params), placeholderData: (p) => p })

const shipmentFamilies = [['b2b', 'batches'], ['b2b', 'requests'], ['b2b', 'dashboard'], ['b2b', 'cod']]

export const useImportShipments = (onSuccess) =>
  useApiMutation({ mutationFn: b2bApi.importShipments, invalidate: shipmentFamilies, onSuccess, silentErrors: true })

export const useCreateShipment = (onSuccess) =>
  useApiMutation({
    mutationFn: b2bApi.createShipment,
    // Le destinataire peut aussi avoir été ajouté au carnet.
    invalidate: [...shipmentFamilies, ['b2b', 'recipients']],
    successMessage: (r) => i18n.t('pro.newShipment.created', { ref: r.orderReference }),
    onSuccess,
    silentErrors: true,
  })

export const useCancelRequest = () =>
  useApiMutation({
    mutationFn: (r) => b2bApi.cancelRequest(r.id, r.version),
    invalidate: shipmentFamilies,
    successMessage: (r) => i18n.t('pro.shipments.cancelled', { ref: r.orderReference }),
    silentErrors: true,
  })

export const usePublishedCarriers = (enabled = true) =>
  useQuery({ queryKey: b2bKeys.carriers, queryFn: b2bApi.publishedCarriers, enabled, staleTime: 5 * 60_000 })

// ---------------------------------------------------------------- Réservation (module booking, US-B2B-04 CA3)
/** Comparateur : prix TTC des offres pour une demande READY (rien n'est enregistré). */
export const useOffersForRequest = (requestId) =>
  useQuery({ queryKey: b2bKeys.offersFor(requestId), queryFn: () => b2bApi.offersForRequest(requestId), enabled: !!requestId, staleTime: 60_000 })

export const useBookings = (params) =>
  useQuery({ queryKey: b2bKeys.bookings(params), queryFn: () => b2bApi.bookings(params), placeholderData: (p) => p })

const bookingFamilies = [...shipmentFamilies, ['b2b', 'bookings'], ['b2b', 'offers-for']]

export const useBook = (onSuccess) =>
  useApiMutation({ mutationFn: b2bApi.book, invalidate: bookingFamilies, onSuccess, silentErrors: true })

export const useCancelBooking = () =>
  useApiMutation({
    mutationFn: b2bApi.cancelBooking,
    invalidate: bookingFamilies,
    successMessage: (b) => i18n.t('pro.bookings.cancelled', { ref: b.reference }),
    silentErrors: true,
  })

// ---------------------------------------------------------------- Tableau de bord et COD (US-B2B-08)
export const useB2bDashboard = (params) =>
  useQuery({ queryKey: b2bKeys.dashboard(params), queryFn: () => b2bApi.dashboard(params), placeholderData: (p) => p })

export const useCod = (params) => useQuery({ queryKey: b2bKeys.cod(params), queryFn: () => b2bApi.cod(params), placeholderData: (p) => p })

// ---------------------------------------------------------------- Clés d'API (US-B2B-07)
export const useApiKeys = (enabled = true) => useQuery({ queryKey: b2bKeys.apiKeys, queryFn: b2bApi.apiKeys, enabled })

export const useCreateApiKey = (onSuccess) =>
  useApiMutation({ mutationFn: b2bApi.createApiKey, invalidate: [b2bKeys.apiKeys], onSuccess, silentErrors: true })

export const useRevokeApiKey = () =>
  useApiMutation({
    mutationFn: (k) => b2bApi.revokeApiKey(k.id),
    invalidate: [b2bKeys.apiKeys],
    successMessage: (k) => i18n.t('pro.apiKeys.revoked', { name: k.name }),
    silentErrors: true,
  })

/** Lit un fichier choisi par l'utilisateur en texte (UTF-8) pour l'envoyer en JSON { fileName, content }. */
export function readFileAsText(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result ?? '').replace(/^﻿/, ''))
    reader.onerror = () => reject(reader.error)
    reader.readAsText(file, 'utf-8')
  })
}

/** Taille maximale d'un fichier CSV (identique à CsvUploadRequest.MAX_CHARS côté serveur). */
export const CSV_MAX_CHARS = 2_000_000

/** Segments de clientèle professionnelle (BusinessTypes côté serveur). */
export const BUSINESS_TYPES = ['COMPANY', 'ECOMMERCE', 'IMPORT_EXPORT_AGENT', 'FREIGHT_FORWARDER', 'INDUSTRIAL', 'OTHER']

/** Portées d'une clé d'API (ApiScopes côté serveur). */
export const API_SCOPES = ['quotes:read', 'bookings:write', 'tracking:read']
