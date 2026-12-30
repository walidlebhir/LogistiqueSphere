import { http, unwrap } from '../http'

/**
 * Services REST alignés sur le contrat du backend (logisphere/docs/openapi.yaml).
 * Chaque fonction renvoie directement le corps de la réponse (DTO du backend),
 * éventuellement enrichi par un petit normaliseur (nom complet, rôles…) pour l'affichage.
 * Les mêmes chemins sont servis par l'API simulée (src/api/mock) quand VITE_USE_MOCK=true.
 */
const T = (tenantId) => `/api/v1/tenants/${encodeURIComponent(tenantId)}`

/** Nom affichable d'une personne (employé, chauffeur, utilisateur) ; e-mail en repli. */
export const fullNameOf = (p) => [p?.firstName, p?.lastName].filter(Boolean).join(' ') || p?.email || '—'

const withName = (p) => ({ ...p, fullName: fullNameOf(p) })
const withKind = (kind) => (s) => ({ ...s, kind, city: s.address?.city ?? '' })

// --- Comptes et authentification ------------------------------------------------
export const authApi = {
  login: (email, password) => unwrap(http.post('/api/v1/auth/login', { email, password })),
  logout: (refreshToken) => unwrap(http.post('/api/v1/auth/logout', { refreshToken })),
  /** Activation d'un compte invité (lien reçu par e-mail : ?token=…). */
  activate: (body) => unwrap(http.post('/api/v1/auth/activate', body)),
  me: () => unwrap(http.get('/api/v1/auth/me')).then(withName),
  updateMe: (body) => unwrap(http.put('/api/v1/auth/me', body)).then(withName),
  changePassword: (body) => unwrap(http.post('/api/v1/auth/password', body)),
  /** Appartenances aux tenants : la source des rôles côté front (jamais le JWT). */
  myTenants: () => unwrap(http.get('/api/v1/tenants/mine')),
  /** Inscription d'une entreprise de transport (crée le compte ADMIN et un tenant à valider). */
  registerCarrier: (body) => unwrap(http.post('/api/v1/carriers/register', body)),
}

// --- Tenant : paramètres, invitation, dossier ------------------------------------
export const tenantApi = {
  get: (t) => unwrap(http.get(T(t))),
  updateSettings: (t, body) => unwrap(http.put(`${T(t)}/settings`, body)),
  resubmit: (t, name) => unwrap(http.post(`${T(t)}/resubmit`, { name })),
  acceptInvitation: (t) => unwrap(http.post(`${T(t)}/invitation/accept`)),
}

// --- Équipe ------------------------------------------------------------------------
export const employeesApi = {
  list: (t) => unwrap(http.get(`${T(t)}/employees`)).then((l) => l.map(withName)),
  invite: (t, body) => unwrap(http.post(`${T(t)}/employees`, body)).then(withName),
  changeRole: (t, id, body) => unwrap(http.put(`${T(t)}/employees/${id}/role`, body)).then(withName),
  disable: (t, id) => unwrap(http.post(`${T(t)}/employees/${id}/disable`)).then(withName),
  reactivate: (t, id) => unwrap(http.post(`${T(t)}/employees/${id}/reactivate`)).then(withName),
}

// --- Transporteur : profil marketplace, agences, hubs, zones ----------------------
export const carrierApi = {
  profile: (t) => unwrap(http.get(`${T(t)}/carrier/profile`)),
  updateProfile: (t, body) => unwrap(http.put(`${T(t)}/carrier/profile`, body)),
  submitProfile: (t) => unwrap(http.post(`${T(t)}/carrier/profile/submit`)),
  hideProfile: (t) => unwrap(http.post(`${T(t)}/carrier/profile/hide`)),
  /** Agences et hubs fusionnés en une seule liste de « sites ». */
  sites: async (t) => {
    const [agencies, hubs] = await Promise.all([
      unwrap(http.get(`${T(t)}/carrier/agencies`)),
      unwrap(http.get(`${T(t)}/carrier/hubs`)),
    ])
    return [...agencies.map(withKind('AGENCY')), ...hubs.map(withKind('HUB'))]
  },
  createAgency: (t, body) => unwrap(http.post(`${T(t)}/carrier/agencies`, body)).then(withKind('AGENCY')),
  createHub: (t, body) => unwrap(http.post(`${T(t)}/carrier/hubs`, body)).then(withKind('HUB')),
  closeSite: (t, site) =>
    unwrap(http.post(`${T(t)}/carrier/${site.kind === 'HUB' ? 'hubs' : 'agencies'}/${site.id}/close`)).then(withKind(site.kind)),
  zones: (t) => unwrap(http.get(`${T(t)}/carrier/coverage-zones`)),
  createZone: (t, body) => unwrap(http.post(`${T(t)}/carrier/coverage-zones`, body)),
  deleteZone: (t, id) => unwrap(http.delete(`${T(t)}/carrier/coverage-zones/${id}`)),
}

// --- Flotte ----------------------------------------------------------------------------
export const vehiclesApi = {
  /** Liste paginée : filtres status, type, agencyId, search, includeArchived. */
  list: (t, params) => unwrap(http.get(`${T(t)}/vehicles`, { params })),
  get: (t, id) => unwrap(http.get(`${T(t)}/vehicles/${id}`)),
  create: (t, body) => unwrap(http.post(`${T(t)}/vehicles`, body)),
  update: (t, id, body) => unwrap(http.put(`${T(t)}/vehicles/${id}`, body)),
  /** action : maintenance | out-of-service | return-to-service | archive */
  transition: (t, id, action, body) => unwrap(http.post(`${T(t)}/vehicles/${id}/${action}`, body)),
  documentAlerts: (t, withinDays = 30) => unwrap(http.get(`${T(t)}/vehicles/document-alerts`, { params: { withinDays } })),
}

// --- Chauffeurs ------------------------------------------------------------------------
export const driversApi = {
  list: (t, params) => unwrap(http.get(`${T(t)}/drivers`, { params })).then((l) => l.map(withName)),
  get: (t, id) => unwrap(http.get(`${T(t)}/drivers/${id}`)).then(withName),
  create: (t, body) => unwrap(http.post(`${T(t)}/drivers`, body)).then(withName),
  update: (t, id, body) => unwrap(http.put(`${T(t)}/drivers/${id}`, body)).then(withName),
  assignVehicle: (t, id, vehicleId) => unwrap(http.put(`${T(t)}/drivers/${id}/vehicle`, { vehicleId })).then(withName),
  licenseAlerts: (t, withinDays = 30) => unwrap(http.get(`${T(t)}/drivers/license-alerts`, { params: { withinDays } })),
  // Espace du chauffeur connecté
  me: (t) => unwrap(http.get(`${T(t)}/drivers/me`)).then(withName),
  startShift: (t, vehicleId) => unwrap(http.post(`${T(t)}/drivers/me/shift/start`, { vehicleId })).then(withName),
  endShift: (t) => unwrap(http.post(`${T(t)}/drivers/me/shift/end`)).then(withName),
}

// --- Dispatch ---------------------------------------------------------------------------
export const dispatchApi = {
  notifications: (t) => unwrap(http.get(`${T(t)}/dispatch-notifications`)),
  operationsShipments: (t, params) => unwrap(http.get(`${T(t)}/shipments`, { params })),
  shipmentHistory: (t, id) => unwrap(http.get(`${T(t)}/shipments/${id}/history`)),
  historyProof: async (t, missionId, proof) => {
    const route = { RECOVERY_PHOTO: 'pickup-proofs', RECOVERY_SIGNATURE: 'pickup-proofs', DAMAGE_PHOTO: 'pickup-proofs',
      DELIVERY_SIGNATURE: 'delivery-signatures', DELIVERY_FAILURE_PHOTO: 'delivery-failure-photos' }[proof.kind]
    if (!route) throw new Error('Unsupported proof type')
    return (await http.get(`${T(t)}/missions/${missionId}/${route}/${proof.id}`, { responseType: 'blob' })).data
  },
  pickupPlanning: (t, params) => unwrap(http.get(`${T(t)}/pickup-planning`, { params })),
  assignPickupAgency: (t, shipmentId, body) => unwrap(http.post(`${T(t)}/pickup-planning/${shipmentId}/assign-agency`, body)),
  deliveryFailures: (t, params) => unwrap(http.get(`${T(t)}/delivery-failures`, { params })),
  retryDelivery: (t, id, body) => unwrap(http.post(`${T(t)}/missions/${id}/retry-delivery`, body)),
  deliveryFailurePhoto: async (t, id, photoId) => (await http.get(`${T(t)}/missions/${id}/delivery-failure-photos/${photoId}`, { responseType: 'blob' })).data,
  planDelivery: (t, id, body) => unwrap(http.post(`${T(t)}/missions/${id}/plan-delivery`, body)),
  planPickup: (t, shipmentId, body) => unwrap(http.post(`${T(t)}/pickup-planning/${shipmentId}/plan`, body)),
  overview: (t, date) => unwrap(http.get(`${T(t)}/operations/overview`, { params: { date } })),
  /** Liste paginée : filtres from, to (dates), status, type, agencyId. */
  missions: (t, params) => unwrap(http.get(`${T(t)}/missions`, { params })),
  mission: (t, id) => unwrap(http.get(`${T(t)}/missions/${id}`)),
  create: (t, body) => unwrap(http.post(`${T(t)}/missions`, body)),
  reschedule: (t, id, body) => unwrap(http.put(`${T(t)}/missions/${id}/schedule`, body)),
  assign: (t, id, body) => unwrap(http.post(`${T(t)}/missions/${id}/assign`, body)),
  cancel: (t, id, reason) => unwrap(http.post(`${T(t)}/missions/${id}/cancel`, { reason })),
}

// --- Missions du chauffeur connecté ------------------------------------------------------
export const myMissionsApi = {
  scanLoad: (t, id, body, key) => unwrap(http.post(`${T(t)}/my-missions/${id}/scan-load`, body, { headers: { 'Idempotency-Key': key } })),
  departDelivery: (t, id, body, key) => unwrap(http.post(`${T(t)}/my-missions/${id}/depart-delivery`, body, { headers: { 'Idempotency-Key': key } })),
  confirmDelivery: (t, id, body, key) => unwrap(http.post(`${T(t)}/my-missions/${id}/confirm-delivery`, body, { headers: { 'Idempotency-Key': key } })),
  failDelivery: (t, id, body, key) => unwrap(http.post(`${T(t)}/my-missions/${id}/fail-delivery`, body, { headers: { 'Idempotency-Key': key } })),
  uploadDeliveryFailurePhoto: (t, id, file) => {
    const form = new FormData()
    form.append('file', file, file.name || 'proof.jpg')
    return unwrap(http.post(`${T(t)}/my-missions/${id}/delivery-failure-photos`, form, { headers: { 'Content-Type': 'multipart/form-data' } }))
  },
  uploadDeliverySignature: (t, id, file) => {
    const form = new FormData()
    form.append('file', file, 'signature.png')
    return unwrap(http.post(`${T(t)}/my-missions/${id}/delivery-signatures`, form, { headers: { 'Content-Type': 'multipart/form-data' } }))
  },
  verifyPickup: (t, id, body) => unwrap(http.post(`${T(t)}/my-missions/${id}/pickup-scan`, body)),
  uploadPickupProof: (t, id, kind, file) => {
    const form = new FormData()
    form.append('kind', kind)
    form.append('file', file, file.name || 'proof.png')
    return unwrap(http.post(`${T(t)}/my-missions/${id}/pickup-proofs`, form, { headers: { 'Content-Type': 'multipart/form-data' } }))
  },
  confirmPickup: (t, id, body, key) => unwrap(http.post(`${T(t)}/my-missions/${id}/confirm-pickup`, body, { headers: { 'Idempotency-Key': key } })),
  pickupContact: (t, id) => unwrap(http.get(`${T(t)}/my-missions/${id}/pickup-contact`)),
  notifications: (t) => unwrap(http.get(`${T(t)}/my-mission-notifications`)),
  list: (t, params) => unwrap(http.get(`${T(t)}/my-missions`, { params })),
  accept: (t, id) => unwrap(http.post(`${T(t)}/my-missions/${id}/accept`)),
  decline: (t, id, reason) => unwrap(http.post(`${T(t)}/my-missions/${id}/decline`, { reason })),
  start: (t, id) => unwrap(http.post(`${T(t)}/my-missions/${id}/start`)),
  complete: (t, id) => unwrap(http.post(`${T(t)}/my-missions/${id}/complete`)),
  fail: (t, id, reason, key) => unwrap(http.post(`${T(t)}/my-missions/${id}/fail`, { reason }, key ? { headers: { 'Idempotency-Key': key } } : undefined)),
}

// --- Incidents -----------------------------------------------------------------------------
export const incidentsApi = {
  list: (t, params) => unwrap(http.get(`${T(t)}/incidents`, { params })),
  get: (t, id) => unwrap(http.get(`${T(t)}/incidents/${id}`)),
  report: (t, body) => unwrap(http.post(`${T(t)}/incidents`, body)),
  escalate: (t, id) => unwrap(http.post(`${T(t)}/incidents/${id}/escalate`)),
  resolve: (t, id, note) => unwrap(http.post(`${T(t)}/incidents/${id}/resolve`, { note })),
}

// --- Abonnement et audit ----------------------------------------------------------------------
export const subscriptionApi = {
  usage: (t) => unwrap(http.get(`${T(t)}/subscription/usage`)),
}

export const auditApi = {
  list: (t, params) => unwrap(http.get(`${T(t)}/audit-events`, { params })),
}

// --- Offres du transporteur, grilles tarifaires et simulateur (modules marketplace et pricing) ----------
export const offersApi = {
  list: (t) => unwrap(http.get(`${T(t)}/offers`)),
  get: (t, id) => unwrap(http.get(`${T(t)}/offers/${id}`)),
  create: (t, body) => unwrap(http.post(`${T(t)}/offers`, body)),
  update: (t, id, body) => unwrap(http.put(`${T(t)}/offers/${id}`, body)),
  /** action : submit (DRAFT → validation LogiFlow) | suspend | resume ; version = verrou optimiste. */
  transition: (t, offer, action) => unwrap(http.post(`${T(t)}/offers/${offer.id}/${action}`, null, { params: { version: offer.version } })),
  rateCards: (t, offerId) => unwrap(http.get(`${T(t)}/offers/${offerId}/rate-cards`)),
  createRateCard: (t, offerId, body) => unwrap(http.post(`${T(t)}/offers/${offerId}/rate-cards`, body)),
  closeRateCard: (t, offerId, cardId, lastDay) => unwrap(http.post(`${T(t)}/offers/${offerId}/rate-cards/${cardId}/close`, null, { params: { lastDay } })),
  deleteRateCard: (t, offerId, cardId) => unwrap(http.delete(`${T(t)}/offers/${offerId}/rate-cards/${cardId}`)),
  /** Devis exact d'un client, non enregistré (US-COM-04 CA4). */
  simulate: (t, offerId, body) => unwrap(http.post(`${T(t)}/offers/${offerId}/simulate`, body)),
}

// --- File des demandes de réservation du transporteur (module booking, US-COM-08) ----------------
export const carrierBookingsApi = {
  /** Page : status, page, size ; PENDING_ACCEPTANCE triées par échéance SLA. */
  list: (t, params) => unwrap(http.get(`${T(t)}/bookings`, { params })),
  get: (t, id) => unwrap(http.get(`${T(t)}/bookings/${id}`)),
  accept: (t, b) => unwrap(http.post(`${T(t)}/bookings/${b.id}/accept`, null, { params: { version: b.version } })),
  acceptAll: (t, bookingIds) => unwrap(http.post(`${T(t)}/bookings/accept`, { bookingIds })),
  /** reason : ZONE_NOT_SERVED | CAPACITY | REFUSED_GOODS | OTHER (commentaire obligatoire). */
  reject: (t, b, reason, comment) => unwrap(http.post(`${T(t)}/bookings/${b.id}/reject`, { reason, comment, version: b.version })),
}

// --- Marketplace publique (sans compte) : /api/v1/public/marketplace ----------------------
export const catalogApi = {
  /**
   * Recherche de transporteurs (page) : q, city, serviceType, homePickup, relayDropoff, cod, minRating,
   * sort (RATING | DELAY | NAME), page, size. Seuls les transporteurs publiés d'une entreprise active (RG-VIS-01).
   */
  search: (params) => unwrap(http.get('/api/v1/public/marketplace/carriers', { params })),
  /** Fiche publique : profil, zones, offres publiées, capacités de flotte agrégées, avis approuvés. */
  carrier: (carrierId) => unwrap(http.get(`/api/v1/public/marketplace/carriers/${encodeURIComponent(carrierId)}`)),
  /** Estimation de prix des offres d'un transporteur : originCity, destinationCity, weightKg, dimensions (cm). */
  estimate: (carrierId, params) => unwrap(http.get(`/api/v1/public/marketplace/carriers/${encodeURIComponent(carrierId)}/estimate`, { params })),
}

// --- Client professionnel (B2B) : /api/v1/customers/me/organization ---------------------
const ORG = '/api/v1/customers/me/organization'

/** Télécharge une réponse texte (CSV) sous forme de fichier, sans exposer de jeton dans une URL. */
export async function downloadText(url, fileName, params) {
  const { data } = await http.get(url, { params, responseType: 'text', transformResponse: (d) => d })
  const blob = new Blob([data], { type: 'text/csv;charset=utf-8' })
  const href = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = href
  a.download = fileName
  a.click()
  URL.revokeObjectURL(href)
}

export const customerApi = {
  /** Inscription publique d'un client professionnel (séparée de l'inscription transporteur). */
  registerBusiness: (body) => unwrap(http.post('/api/v1/customers/register/business', body)),
  /** Profil client du compte connecté ; null si le compte n'a pas de profil client (404). */
  me: () =>
    unwrap(http.get('/api/v1/customers/me')).catch((e) => {
      if (e.status === 404) return null
      throw e
    }),
}

export const publicTrackingApi = {
  lookup: (trackingNumber) => unwrap(http.get('/api/v1/public/tracking', { params: { trackingNumber }, skipAuth: true })),
}

export const guestTrackingApi = {
  lookup: (token, signal) => unwrap(http.get('/api/v1/public/tracking/guest', { headers: { 'X-Guest-Tracking-Token': token }, skipAuth: true, signal })),
}

export const customerTrackingApi = {
  guestLink: (bookingId) => unwrap(http.get(`/api/v1/customers/me/bookings/${encodeURIComponent(bookingId)}/guest-tracking`)),
  revokeGuestLink: (bookingId) => unwrap(http.post(`/api/v1/customers/me/bookings/${encodeURIComponent(bookingId)}/guest-tracking/revoke`)),
  list: (params) => unwrap(http.get('/api/v1/customers/me/bookings', { params })),
  history: (bookingId) => unwrap(http.get(`/api/v1/customers/me/bookings/${encodeURIComponent(bookingId)}/history`)),
}

export const b2bApi = {
  organization: () => unwrap(http.get(ORG)),
  updateOrganization: (body) => unwrap(http.put(ORG, body)),
  members: () => unwrap(http.get(`${ORG}/members`)).then((l) => l.map(withName)),
  inviteMember: (body) => unwrap(http.post(`${ORG}/members`, body)).then(withName),
  changeMemberRole: (id, role) => unwrap(http.put(`${ORG}/members/${id}/role`, { role })).then(withName),
  removeMember: (id) => unwrap(http.delete(`${ORG}/members/${id}`)).then(withName),
  recipients: (params) => unwrap(http.get(`${ORG}/recipients`, { params })),
  addRecipient: (body) => unwrap(http.post(`${ORG}/recipients`, body)),
  importRecipients: (body) => unwrap(http.post(`${ORG}/recipients/import`, body)),
  archiveRecipient: (id) => unwrap(http.delete(`${ORG}/recipients/${id}`)),
  downloadTemplate: () => downloadText(`${ORG}/shipment-imports/template`, 'modele_import_expeditions.csv'),
  importShipments: (body) => unwrap(http.post(`${ORG}/shipment-imports`, body)),
  batches: (params) => unwrap(http.get(`${ORG}/shipment-imports`, { params })),
  downloadErrors: (batchId) => downloadText(`${ORG}/shipment-imports/${batchId}/errors.csv`, `erreurs_import_${batchId.slice(0, 8)}.csv`),
  shipmentRequests: (params) => unwrap(http.get(`${ORG}/shipment-requests`, { params })),
  /** Une seule expédition (un colis) saisie à la main, sans fichier (canal MANUAL). */
  createShipment: (body) => unwrap(http.post(`${ORG}/shipment-requests`, body)),
  cancelRequest: (id, version) => unwrap(http.post(`${ORG}/shipment-requests/${id}/cancel`, null, { params: { version } })),
  dashboard: (params) => unwrap(http.get(`${ORG}/dashboard`, { params })),
  exportCsv: (params) => downloadText(`${ORG}/dashboard/export.csv`, 'expeditions.csv', params),
  cod: (params) => unwrap(http.get(`${ORG}/cod`, { params })),
  apiKeys: () => unwrap(http.get(`${ORG}/api-keys`)),
  createApiKey: (body) => unwrap(http.post(`${ORG}/api-keys`, body)),
  revokeApiKey: (id) => unwrap(http.post(`${ORG}/api-keys/${id}/revoke`)),
  /** Comparateur : offres chiffrées pour une demande READY (moins chère d'abord), puis indisponibles avec motif. */
  offersForRequest: (requestId) => unwrap(http.get(`${ORG}/shipment-requests/${requestId}/offers`)),
  /** Réserve une ou plusieurs demandes READY chez une offre (une réservation par demande). */
  book: (body) => unwrap(http.post(`${ORG}/bookings`, body)),
  bookings: (params) => unwrap(http.get(`${ORG}/bookings`, { params })),
  shipmentStatus: (id) => unwrap(http.get(`${ORG}/bookings/${id}/shipment-status`)),
  downloadLabel: async (booking) => {
    const { data } = await http.get(`${ORG}/bookings/${booking.id}/label`, { responseType: 'blob' })
    if (!(data instanceof Blob) || data.type !== 'application/pdf' || await data.slice(0, 5).text() !== '%PDF-') {
      throw new Error('Invalid PDF')
    }
    const href = URL.createObjectURL(data)
    const link = document.createElement('a')
    link.href = href
    link.download = `etiquette-${booking.trackingNumber}.pdf`
    document.body.appendChild(link)
    link.click()
    link.remove()
    setTimeout(() => URL.revokeObjectURL(href), 1000)
  },
  cancelBooking: (b) => unwrap(http.post(`${ORG}/bookings/${b.id}/cancel`, null, { params: { version: b.version } })),
  /** Transporteurs publiés (choix du transporteur d'un lot). */
  publishedCarriers: () => unwrap(http.get('/api/v1/carriers/published')),
}
