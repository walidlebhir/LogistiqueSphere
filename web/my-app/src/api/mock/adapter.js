import { AxiosError } from 'axios'
import { createDb, isoDate, PASSWORD, TENANT_ID, today } from './db'
import { b2bRoutes } from './b2bRoutes'
import { catalogRoutes } from './catalogRoutes'
import { bookingRoutes } from './bookingRoutes'
import { carrierNameOf } from './market'

/**
 * Adaptateur axios qui simule le backend Spring (mêmes chemins, mêmes DTO, mêmes codes d'erreur
 * que logisphere/docs/openapi.yaml). Il reproduit les contrôles serveur utiles à l'interface :
 * authentification, appartenance et rôle (ADMIN toujours autorisé), 404 cross-tenant, verrou optimiste
 * (409 STALE_VERSION), quotas (403 QUOTA_EXCEEDED), validation (400 VALIDATION_ERROR) et règles métier (422).
 */
const db = createDb()
const pickupNotifications = []
const pickupProofs = new Map()
const pickupConfirmations = new Map()
const pickupFailures = new Map()
const deliveryLoads = new Map()
const deliveryCommands = new Map()
const deliveryNotices = new Map()
const deliveryFailureDetails = new Map()
const operationalFacts = []
const publicTrackingHits = []
const LATENCY_MS = 300
const ACCESS_TTL_MS = 15 * 60 * 1000

/** accessToken → { userId, exp } ; refreshToken → userId (rotation à chaque refresh). */
const accessTokens = new Map()
const refreshTokens = new Map()
const revokedTokens = new Set()

// ---------------------------------------------------------------------------- outils
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const nowIso = () => new Date().toISOString()
const clone = (o) => structuredClone(o)

class HttpProblem {
  constructor(status, code, detail, extra = {}) {
    Object.assign(this, { status, code, detail, extra })
  }
}
const fail = (status, code, detail, extra) => {
  throw new HttpProblem(status, code, detail, extra)
}
const notFound = (what = 'Ressource') => fail(404, 'NOT_FOUND', `${what} introuvable`)
const businessRule = (code, detail) => fail(422, code, detail)

/** 400 VALIDATION_ERROR si des champs obligatoires manquent (errors : champ → message). */
function requireFields(body, fields) {
  const errors = {}
  for (const f of fields) {
    const v = body[f]
    if (v == null || (typeof v === 'string' && !v.trim()) || (Array.isArray(v) && !v.length)) errors[f] = 'ne doit pas être vide'
  }
  if (Object.keys(errors).length) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors })
}

function issueTokens(userId) {
  const accessToken = `at-${crypto.randomUUID()}`
  // Le jeton porte l'identifiant : la session survit au rechargement de la page (la base simulée, elle, repart de zéro).
  const refreshToken = `rt.${userId}.${crypto.randomUUID()}`
  accessTokens.set(accessToken, { userId, exp: Date.now() + ACCESS_TTL_MS })
  refreshTokens.set(refreshToken, userId)
  return {
    tokenType: 'Bearer', accessToken, refreshToken,
    accessTokenExpiresAt: new Date(Date.now() + ACCESS_TTL_MS).toISOString(),
    refreshTokenExpiresAt: new Date(Date.now() + 30 * 86_400_000).toISOString(),
  }
}

function currentUserId(headers) {
  const token = String(headers?.Authorization ?? headers?.authorization ?? '').replace('Bearer ', '')
  const session = accessTokens.get(token)
  if (!session || session.exp < Date.now()) fail(401, 'UNAUTHENTICATED', 'Authentification requise')
  return session.userId
}

/** Appartenance active au tenant + rôle autorisé (ADMIN toujours, sauf `exact`). */
function membership(userId, tenantId, roles = [], { exact = false, allowInvited = false } = {}) {
  if (tenantId !== TENANT_ID) notFound('Tenant')
  const me = db.employees.find((e) => e.userId === userId)
  if (!me || me.status === 'DISABLED' || (!allowInvited && me.status !== 'ACTIVE')) notFound('Tenant')
  const allowed = roles.length === 0 || roles.includes(me.role) || (!exact && me.role === 'ADMIN')
  if (!allowed) fail(403, 'FORBIDDEN', 'Votre rôle ne permet pas cette action')
  return me
}

function checkVersion(entity, version) {
  if (version == null) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { version: 'ne doit pas être nul' } })
  if (version !== entity.version) fail(409, 'STALE_VERSION', 'La ressource a été modifiée entre-temps ; rechargez et réessayez')
}

function page(list, query) {
  const p = Number(query.page ?? 0)
  const size = Number(query.size ?? 20)
  return { content: list.slice(p * size, p * size + size), page: p, size, totalElements: list.length, totalPages: Math.max(1, Math.ceil(list.length / size)) }
}

function audit(userId, action, entityType, entityId, details = '') {
  db.audit.unshift({ id: crypto.randomUUID(), actorUserId: userId, action, entityType, entityId, details, occurredAt: nowIso() })
}

const findOr404 = (list, id, what) => list.find((x) => x.id === id) ?? notFound(what)
const daysLeft = (date) => Math.ceil((new Date(date) - new Date(today())) / 86_400_000)
const severityOf = (d) => (d < 0 ? 'EXPIRED' : d <= 7 ? 'CRITICAL' : 'WARNING')
const sites = () => [...db.agencies, ...db.hubs]
const isActiveSite = (id) => sites().some((s) => s.id === id && s.status === 'ACTIVE')

// ---------------------------------------------------------------------------- vues (DTO)
const vehicleView = (v) => {
  const documentsValid = daysLeft(v.insuranceExpiry) >= 0 && daysLeft(v.inspectionExpiry) >= 0
  return { ...v, documentsValid, assignable: documentsValid && v.status === 'AVAILABLE' && !v.archivedAt }
}
const driverView = (d) => ({
  ...d,
  licenseValid: !!d.licenseExpiry && daysLeft(d.licenseExpiry) >= 0,
  currentVehiclePlate: db.vehicles.find((v) => v.id === d.currentVehicleId)?.plateNumber ?? null,
})

// RG-FLT-02 : moto → A ; utilitaire → B ; camion → C ; semi-remorque → CE (une catégorie supérieure couvre l'inférieure).
const LICENSE_FOR_TYPE = { MOTORBIKE: ['A', 'B', 'C', 'CE'], VAN: ['B', 'C', 'CE'], TRUCK: ['C', 'CE'], SEMI_TRAILER: ['CE'] }
const canDrive = (categories, type) => categories.some((c) => LICENSE_FOR_TYPE[type].includes(c))
const LICENSE_CATEGORIES = ['A', 'B', 'C', 'CE', 'D']

function usage() {
  const counts = {
    USERS: db.employees.filter((e) => e.status !== 'DISABLED').length,
    VEHICLES: db.vehicles.filter((v) => !v.archivedAt).length,
    ...db.usageCounters,
  }
  const start = new Date()
  start.setDate(1)
  return Object.entries(db.quotas).map(([metric, limit]) => ({
    metric, used: counts[metric] ?? 0, limit, percentUsed: Math.round(((counts[metric] ?? 0) / limit) * 100),
    periodStart: start.toISOString().slice(0, 10), periodEnd: isoDate(30),
  }))
}
const quota = (metric) => {
  const u = usage().find((q) => q.metric === metric)
  if (u.used >= u.limit) fail(403, 'QUOTA_EXCEEDED', `Quota ${metric} atteint (limite ${u.limit}). Demandez un changement d'offre.`, { metric, limit: u.limit })
}

function documentAlerts(withinDays) {
  const out = []
  for (const v of db.vehicles.filter((x) => !x.archivedAt)) {
    for (const [document, date] of [['INSURANCE', v.insuranceExpiry], ['TECHNICAL_INSPECTION', v.inspectionExpiry]]) {
      const d = daysLeft(date)
      if (d <= withinDays) out.push({ subjectType: 'VEHICLE', subjectId: v.id, label: `${v.plateNumber} · ${v.label}`, document, expiresOn: date, daysLeft: d, severity: severityOf(d) })
    }
  }
  return out
}
function licenseAlerts(withinDays) {
  return db.drivers
    .filter((d) => d.licenseExpiry && daysLeft(d.licenseExpiry) <= withinDays)
    .map((d) => ({ subjectType: 'DRIVER', subjectId: d.id, label: `${d.firstName} ${d.lastName}`, document: 'DRIVING_LICENSE', expiresOn: d.licenseExpiry, daysLeft: daysLeft(d.licenseExpiry), severity: severityOf(daysLeft(d.licenseExpiry)) }))
}

/** Transitions de mission autorisées (machine à états, spec 06). */
function transition(mission, from, to) {
  if (!from.includes(mission.status)) fail(409, 'INVALID_TRANSITION', `Transition ${mission.status} → ${to} interdite`)
  mission.status = to
  mission.updatedAt = nowIso()
  mission.version++
}

// ---------------------------------------------------------------------------- routes
const T = '/api/v1/tenants/:tenantId'
const DISPATCH_READ = ['DISPATCHER', 'FLEET_MANAGER']
const FLEET_READ = ['FLEET_MANAGER', 'DISPATCHER']

const routes = [
  // Espace client professionnel (module customer) : voir b2bRoutes.js.
  ...b2bRoutes({ db, fail, notFound, businessRule, requireFields, page, audit, nowIso }),
  // Marketplace publique (module marketplace), sans authentification : voir catalogRoutes.js.
  ...catalogRoutes({ db, fail, page }),
  // Offres, grilles tarifaires, devis et réservations (modules marketplace, pricing, booking) : voir bookingRoutes.js.
  // Après catalogRoutes, qui crée les données partagées de la marketplace (market.js).
  ...bookingRoutes({ db, fail, notFound, businessRule, requireFields, page, audit, nowIso }),
  ['get', '/api/v1/public/tracking', ({ query }) => {
    limitPublicTracking()
    const raw = String(query.trackingNumber ?? '')
    const number = raw.trim().toUpperCase()
    if (raw.length > 64 || !/^LS[0-9]{12}$/.test(number)) fail(400, 'TRACKING_NUMBER_INVALID', 'Numero de suivi invalide')
    const b = db.market.bookings.find(x => x.shipmentId && x.trackingNumber === number) ?? notFound('Expedition')
    const lastStage = customerVisibleFacts(b).findLast(e => ['SCAN_PICKUP', 'DELIVERED'].includes(e.type))
    return { status: b.shipmentStatus ?? 'CREATED', lastCity: lastStage?.city ?? null, estimatedDeliveryAt: b.estimatedDeliveryAt ?? null }
  }, { public: true }],
  ['get', '/api/v1/public/tracking/guest', ({ headers }) => {
    limitPublicTracking()
    const token = headers?.get?.('X-Guest-Tracking-Token') ?? headers?.['X-Guest-Tracking-Token']
    const b = /^[A-Za-z0-9_-]{43}$/.test(token ?? '') && db.market.bookings.find(x => x.guestTrackingToken === token)
    if (!b || !guestLinkView(b).active) fail(404, 'GUEST_TRACKING_UNAVAILABLE', 'Lien de suivi indisponible')
    const events = customerVisibleFacts(b)
    const delivered = events.findLast(e => e.type === 'DELIVERED')
    return { trackingNumber: b.trackingNumber, status: b.shipmentStatus ?? 'CREATED', carrierName: carrierNameOf(db, b.tenantId),
      estimatedDeliveryAt: b.estimatedDeliveryAt ?? null, events,
      deliveryProof: delivered && b.shipmentStatus === 'DELIVERED' ? { method: 'SIGNATURE', deliveredAt: delivered.occurredAt } : null }
  }, { public: true }],
  ['get', '/api/v1/customers/me/bookings/:bookingId/guest-tracking', ({ userId, params }) => {
    const b = customerTrackingBookings(userId).find(x => x.id === params.bookingId) ?? notFound('Expedition')
    b.guestTrackingToken ??= newGuestToken()
    return guestLinkView(b)
  }],
  ['post', '/api/v1/customers/me/bookings/:bookingId/guest-tracking/revoke', ({ userId, params }) => {
    const b = customerTrackingBookings(userId).find(x => x.id === params.bookingId) ?? notFound('Expedition')
    b.guestTrackingRevokedAt ??= nowIso()
    return guestLinkView(b)
  }],
  ['get', '/api/v1/customers/me/bookings', ({ userId, query }) => {
    return page(customerTrackingBookings(userId).sort((a, b) => b.confirmedAt.localeCompare(a.confirmedAt))
      .map(b => ({ bookingId: b.id, trackingNumber: b.trackingNumber, carrierName: carrierNameOf(db, b.tenantId), confirmedAt: b.confirmedAt })), query)
  }],
  ['get', '/api/v1/customers/me/bookings/:bookingId/history', ({ userId, params }) => {
    const b = customerTrackingBookings(userId).find(x => x.id === params.bookingId) ?? notFound('Expedition')
    const events = customerVisibleFacts(b)
    const delivered = events.findLast(e => e.type === 'DELIVERED')
    return { trackingNumber: b.trackingNumber, status: b.shipmentStatus ?? 'CREATED', carrierName: carrierNameOf(db, b.tenantId),
      estimatedDeliveryAt: b.estimatedDeliveryAt ?? null, parcels: [{ barcode: `${b.trackingNumber}-1`, status: b.shipmentStatus ?? 'CREATED' }],
      events, deliveryProof: delivered && b.shipmentStatus === 'DELIVERED' ? { method: 'SIGNATURE', deliveredAt: delivered.occurredAt } : null }
  }],
  // ----- Authentification --------------------------------------------------------
  ['post', '/api/v1/auth/login', ({ body }) => {
    const user = db.users.find((u) => u.email === String(body.email ?? '').toLowerCase())
    if (!user || body.password !== (user.password ?? PASSWORD)) fail(401, 'BAD_CREDENTIALS', 'Identifiants invalides')
    if (user.status !== 'ACTIVE') fail(401, 'ACCOUNT_DISABLED', 'Compte désactivé')
    return issueTokens(user.id)
  }, { public: true }],
  ['post', '/api/v1/auth/refresh', ({ body }) => {
    const claimed = String(body.refreshToken ?? '').split('.')[1]
    const userId = refreshTokens.get(body.refreshToken) ?? (db.users.some((u) => u.id === claimed) && !revokedTokens.has(body.refreshToken) ? claimed : null)
    if (!userId) fail(401, 'INVALID_REFRESH_TOKEN', 'Session expirée')
    revokedTokens.add(body.refreshToken)
    refreshTokens.delete(body.refreshToken)
    return issueTokens(userId)
  }, { public: true }],
  ['post', '/api/v1/auth/logout', ({ body }) => (refreshTokens.delete(body.refreshToken), revokedTokens.add(body.refreshToken), null), { public: true, status: 204 }],
  ['post', '/api/v1/auth/activate', ({ body }) => {
    requireFields(body, ['token', 'password', 'firstName', 'lastName'])
    const invited = db.employees.find((e) => e.status === 'INVITED' && !e.userId && `invite-${e.id}` === body.token)
    if (!invited) fail(404, 'NOT_FOUND', 'Invitation inconnue ou expirée')
    const user = { id: crypto.randomUUID(), email: invited.email, firstName: body.firstName, lastName: body.lastName, phone: null, locale: 'fr', status: 'ACTIVE', password: body.password }
    db.users.push(user)
    Object.assign(invited, { userId: user.id, firstName: body.firstName, lastName: body.lastName })
    return issueTokens(user.id)
  }, { public: true }],
  ['get', '/api/v1/auth/me', ({ userId }) => publicUser(findOr404(db.users, userId, 'Utilisateur'))],
  ['put', '/api/v1/auth/me', ({ userId, body }) => {
    const u = findOr404(db.users, userId, 'Utilisateur')
    for (const k of ['firstName', 'lastName', 'phone', 'locale']) if (body[k] !== undefined) u[k] = body[k]
    return publicUser(u)
  }],
  ['post', '/api/v1/auth/password', ({ userId, body }) => {
    requireFields(body, ['currentPassword', 'newPassword'])
    const u = findOr404(db.users, userId, 'Utilisateur')
    if (body.currentPassword !== (u.password ?? PASSWORD)) businessRule('BAD_CREDENTIALS', 'Mot de passe actuel incorrect')
    if (body.newPassword.length < 10) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { newPassword: 'la taille doit être comprise entre 10 et 200' } })
    u.password = body.newPassword
    return null
  }, { status: 204 }],
  ['post', '/api/v1/carriers/register', ({ body }) => {
    requireFields(body, ['email', 'password', 'firstName', 'lastName', 'legalName'])
    if (db.users.some((u) => u.email === body.email.toLowerCase())) fail(409, 'CONFLICT', 'Un compte existe déjà avec cet e-mail')
    return { userId: crypto.randomUUID(), tenantId: crypto.randomUUID(), carrierId: crypto.randomUUID(), tenantStatus: 'UNDER_REVIEW' }
  }, { public: true, status: 201 }],

  // ----- Tenant -----------------------------------------------------------------------
  ['get', '/api/v1/tenants/mine', ({ userId }) =>
    db.employees.filter((e) => e.userId === userId && e.status !== 'DISABLED').map((e) => ({
      tenantId: TENANT_ID, name: db.tenant.name, tenantStatus: db.tenant.status, role: e.role, membershipStatus: e.status, agencyId: e.agencyId ?? null,
    }))],
  ['get', T, () => db.tenant, { roles: [] }],
  ['put', `${T}/settings`, ({ body, userId }) => {
    requireFields(body, ['defaultCurrency', 'timezone', 'defaultLocale'])
    Object.assign(db.tenant, { defaultCurrency: body.defaultCurrency, timezone: body.timezone, defaultLocale: body.defaultLocale, autoAcceptBookings: !!body.autoAcceptBookings })
    audit(userId, 'TENANT_SETTINGS_UPDATED', 'TENANT', TENANT_ID)
    return db.tenant
  }, { roles: ['ADMIN'] }],
  ['post', `${T}/resubmit`, () => {
    if (db.tenant.status !== 'REJECTED') fail(409, 'INVALID_TRANSITION', 'Seul un dossier refusé peut être resoumis')
    return db.tenant
  }, { roles: ['ADMIN'] }],
  ['post', `${T}/invitation/accept`, ({ me }) => {
    if (me.status !== 'INVITED') fail(409, 'INVALID_TRANSITION', 'Invitation déjà acceptée')
    Object.assign(me, { status: 'ACTIVE', joinedAt: nowIso() })
    return me
  }, { roles: [], allowInvited: true }],

  // ----- Équipe -----------------------------------------------------------------------
  ['get', `${T}/employees`, () => db.employees, { roles: ['ADMIN'] }],
  ['post', `${T}/employees`, ({ body, userId }) => {
    requireFields(body, ['email', 'role'])
    quota('USERS')
    if (db.employees.some((e) => e.email === body.email.toLowerCase() && e.status !== 'DISABLED')) fail(409, 'CONFLICT', 'Cette personne est déjà membre')
    if (body.agencyId && !db.agencies.some((a) => a.id === body.agencyId && a.status === 'ACTIVE')) businessRule('AGENCY_NOT_FOUND', 'Agence inconnue ou fermée')
    const e = { id: crypto.randomUUID(), userId: null, email: body.email.toLowerCase(), firstName: null, lastName: null, role: body.role, agencyId: body.agencyId ?? null, status: 'INVITED', invitedAt: nowIso(), joinedAt: null }
    db.employees.push(e)
    audit(userId, 'EMPLOYEE_INVITED', 'EMPLOYEE', e.id, `${e.email} (${e.role})`)
    return e
  }, { roles: ['ADMIN'], status: 201 }],
  ['put', `${T}/employees/:employeeId/role`, ({ params, body, userId }) => {
    requireFields(body, ['role'])
    const e = findOr404(db.employees, params.employeeId, 'Employé')
    const admins = db.employees.filter((x) => x.role === 'ADMIN' && x.status === 'ACTIVE')
    if (e.role === 'ADMIN' && body.role !== 'ADMIN' && admins.length <= 1) businessRule('LAST_ADMIN', 'Le dernier administrateur actif ne peut pas perdre son rôle')
    Object.assign(e, { role: body.role, agencyId: body.agencyId ?? null })
    audit(userId, 'EMPLOYEE_ROLE_CHANGED', 'EMPLOYEE', e.id, body.role)
    return e
  }, { roles: ['ADMIN'] }],
  ['post', `${T}/employees/:employeeId/disable`, ({ params, userId }) => {
    const e = findOr404(db.employees, params.employeeId, 'Employé')
    if (e.role === 'ADMIN' && db.employees.filter((x) => x.role === 'ADMIN' && x.status === 'ACTIVE').length <= 1) businessRule('LAST_ADMIN', 'Le dernier administrateur actif ne peut pas être désactivé')
    e.status = 'DISABLED'
    audit(userId, 'EMPLOYEE_DISABLED', 'EMPLOYEE', e.id)
    return e
  }, { roles: ['ADMIN'] }],
  ['post', `${T}/employees/:employeeId/reactivate`, ({ params, userId }) => {
    const e = findOr404(db.employees, params.employeeId, 'Employé')
    quota('USERS')
    e.status = e.userId ? 'ACTIVE' : 'INVITED'
    audit(userId, 'EMPLOYEE_REACTIVATED', 'EMPLOYEE', e.id)
    return e
  }, { roles: ['ADMIN'] }],

  // ----- Transporteur : profil, agences, hubs, zones ----------------------------------
  ['get', `${T}/carrier/profile`, () => db.profile, { roles: [] }],
  ['put', `${T}/carrier/profile`, ({ body, userId }) => {
    requireFields(body, ['displayName'])
    if (body.logoUrl && !/^https:\/\/.+/.test(body.logoUrl)) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { logoUrl: 'doit commencer par https://' } })
    Object.assign(db.profile, body)
    // RG : une modification d'un profil publié repasse en validation.
    if (db.profile.marketplaceStatus === 'PUBLISHED') db.profile.marketplaceStatus = 'PENDING_VALIDATION'
    audit(userId, 'CARRIER_PROFILE_UPDATED', 'CARRIER', db.profile.id)
    return db.profile
  }, { roles: ['SALES'] }],
  ['post', `${T}/carrier/profile/submit`, () => {
    if (!['HIDDEN', 'PENDING_VALIDATION'].includes(db.profile.marketplaceStatus)) fail(409, 'INVALID_TRANSITION', 'Profil déjà publié ou bloqué')
    db.profile.marketplaceStatus = 'PENDING_VALIDATION'
    return db.profile
  }, { roles: ['ADMIN'] }],
  ['post', `${T}/carrier/profile/hide`, () => {
    if (db.profile.marketplaceStatus === 'BLOCKED') fail(409, 'INVALID_TRANSITION', 'Profil bloqué par LogiFlow')
    db.profile.marketplaceStatus = 'HIDDEN'
    return db.profile
  }, { roles: ['ADMIN'] }],
  ['get', `${T}/carrier/agencies`, () => db.agencies, { roles: [] }],
  ['get', `${T}/carrier/hubs`, () => db.hubs, { roles: [] }],
  ['post', `${T}/carrier/agencies`, ({ body, userId }) => createSite('AGENCY', body, userId), { roles: ['ADMIN'], status: 201 }],
  ['post', `${T}/carrier/hubs`, ({ body, userId }) => createSite('HUB', body, userId), { roles: ['ADMIN'], status: 201 }],
  ['post', `${T}/carrier/agencies/:siteId/close`, ({ params, userId }) => closeSite(db.agencies, params.siteId, userId), { roles: ['ADMIN'] }],
  ['post', `${T}/carrier/hubs/:siteId/close`, ({ params, userId }) => closeSite(db.hubs, params.siteId, userId), { roles: ['ADMIN'] }],
  ['get', `${T}/carrier/coverage-zones`, () => db.zones, { roles: [] }],
  ['post', `${T}/carrier/coverage-zones`, ({ body }) => {
    requireFields(body, ['name', 'countryCode'])
    const z = { id: crypto.randomUUID(), region: null, city: null, postalCodes: [], excluded: false, ...body }
    db.zones.push(z)
    return z
  }, { roles: ['ADMIN'], status: 201 }],
  ['delete', `${T}/carrier/coverage-zones/:zoneId`, ({ params }) => {
    findOr404(db.zones, params.zoneId, 'Zone')
    db.zones = db.zones.filter((z) => z.id !== params.zoneId)
    return null
  }, { roles: ['ADMIN'], status: 204 }],

  // ----- Flotte -----------------------------------------------------------------------
  ['get', `${T}/vehicles/document-alerts`, ({ query }) => documentAlerts(Number(query.withinDays ?? 30)), { roles: FLEET_READ }],
  ['get', `${T}/vehicles`, ({ query }) => {
    const q = (query.search ?? '').toLowerCase()
    const list = db.vehicles
      .filter((v) => query.includeArchived === 'true' || query.includeArchived === true || !v.archivedAt)
      .filter((v) => !query.status || v.status === query.status)
      .filter((v) => !query.type || v.type === query.type)
      .filter((v) => !query.agencyId || v.agencyId === query.agencyId)
      .filter((v) => !q || `${v.plateNumber} ${v.label}`.toLowerCase().includes(q))
      .map(vehicleView)
    return page(list, query)
  }, { roles: FLEET_READ }],
  ['get', `${T}/vehicles/:vehicleId`, ({ params }) => vehicleView(findOr404(db.vehicles, params.vehicleId, 'Véhicule')), { roles: FLEET_READ }],
  ['post', `${T}/vehicles`, ({ body, userId }) => {
    requireFields(body, ['plateNumber', 'type', 'maxWeightKg', 'maxVolumeM3'])
    quota('VEHICLES')
    const plate = body.plateNumber.trim().toUpperCase()
    if (db.vehicles.some((v) => v.plateNumber === plate)) fail(409, 'PLATE_ALREADY_EXISTS', `Immatriculation ${plate} déjà enregistrée`)
    if (body.agencyId && !isActiveSite(body.agencyId)) businessRule('AGENCY_NOT_FOUND', 'Site de rattachement inconnu ou fermé')
    const v = { id: crypto.randomUUID(), label: null, agencyId: null, equipment: [], insuranceExpiry: null, inspectionExpiry: null, ...body, plateNumber: plate, status: 'AVAILABLE', archivedAt: null, createdAt: nowIso(), updatedAt: nowIso(), version: 0 }
    db.vehicles.unshift(v)
    audit(userId, 'VEHICLE_REGISTERED', 'VEHICLE', v.id, plate)
    return vehicleView(v)
  }, { roles: ['FLEET_MANAGER'] }],
  ['put', `${T}/vehicles/:vehicleId`, ({ params, body, userId }) => {
    const v = findOr404(db.vehicles, params.vehicleId, 'Véhicule')
    if (v.archivedAt) businessRule('VEHICLE_ARCHIVED', 'Véhicule archivé')
    checkVersion(v, body.version)
    for (const k of ['label', 'maxWeightKg', 'maxVolumeM3', 'agencyId', 'equipment', 'insuranceExpiry', 'inspectionExpiry']) if (body[k] !== undefined) v[k] = body[k]
    Object.assign(v, { updatedAt: nowIso(), version: v.version + 1 })
    audit(userId, 'VEHICLE_UPDATED', 'VEHICLE', v.id, v.plateNumber)
    return vehicleView(v)
  }, { roles: ['FLEET_MANAGER'] }],
  ['post', `${T}/vehicles/:vehicleId/:action`, ({ params, body, userId }) => {
    const v = findOr404(db.vehicles, params.vehicleId, 'Véhicule')
    if (v.archivedAt) businessRule('VEHICLE_ARCHIVED', 'Véhicule archivé')
    if (body.version != null) checkVersion(v, body.version)
    const rules = {
      maintenance: { from: ['AVAILABLE', 'OUT_OF_SERVICE'], to: 'MAINTENANCE', event: 'VEHICLE_MAINTENANCE' },
      'out-of-service': { from: ['AVAILABLE', 'IN_USE', 'MAINTENANCE'], to: 'OUT_OF_SERVICE', event: 'VEHICLE_OUT_OF_SERVICE', reason: true },
      'return-to-service': { from: ['MAINTENANCE', 'OUT_OF_SERVICE'], to: 'AVAILABLE', event: 'VEHICLE_RETURNED_TO_SERVICE' },
      archive: { from: ['AVAILABLE', 'MAINTENANCE', 'OUT_OF_SERVICE'], to: 'OUT_OF_SERVICE', event: 'VEHICLE_ARCHIVED', archive: true },
    }[params.action]
    if (!rules) notFound()
    if (rules.reason && !body.reason?.trim()) businessRule('REASON_REQUIRED', 'Le motif de mise hors service est obligatoire')
    if (!rules.from.includes(v.status)) fail(409, 'INVALID_TRANSITION', `Transition ${v.status} → ${rules.to} interdite`)
    if (rules.to === 'AVAILABLE' && !vehicleView(v).documentsValid) businessRule('VEHICLE_DOCUMENT_EXPIRED', 'Assurance ou visite technique expirée')
    Object.assign(v, { status: rules.to, updatedAt: nowIso(), version: v.version + 1, archivedAt: rules.archive ? nowIso() : null })
    audit(userId, rules.event, 'VEHICLE', v.id, body.reason ?? '')
    return vehicleView(v)
  }, { roles: ['FLEET_MANAGER'] }],

  // ----- Chauffeurs ----------------------------------------------------------------------
  ['get', `${T}/drivers/license-alerts`, ({ query }) => licenseAlerts(Number(query.withinDays ?? 30)), { roles: FLEET_READ }],
  ['get', `${T}/drivers/me`, ({ me }) => driverView(myDriver(me)), { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/drivers/me/shift/start`, ({ me, body, userId }) => {
    const d = myDriver(me)
    if (d.availability !== 'OFF_DUTY') fail(409, 'INVALID_TRANSITION', 'Service déjà démarré')
    if (!driverView(d).licenseValid) businessRule('LICENSE_EXPIRED', 'Permis expiré : impossible de démarrer le service')
    const vehicleId = body.vehicleId ?? d.currentVehicleId
    if (!vehicleId) businessRule('VEHICLE_REQUIRED', 'Choisissez le véhicule utilisé pour ce service')
    const v = findOr404(db.vehicles, vehicleId, 'Véhicule')
    if (!vehicleView(v).assignable && v.id !== d.currentVehicleId) businessRule('VEHICLE_NOT_ASSIGNABLE', 'Véhicule indisponible')
    if (!canDrive(d.licenseCategories, v.type)) businessRule('LICENSE_CATEGORY_MISMATCH', 'Catégorie de permis incompatible avec ce véhicule')
    Object.assign(d, { availability: 'AVAILABLE', currentVehicleId: v.id, version: d.version + 1 })
    audit(userId, 'DRIVER_SHIFT_STARTED', 'DRIVER', d.id)
    return driverView(d)
  }, { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/drivers/me/shift/end`, ({ me, userId }) => {
    const d = myDriver(me)
    if (d.availability === 'ON_MISSION') businessRule('DRIVER_ON_MISSION', 'Terminez votre mission en cours avant de finir le service')
    Object.assign(d, { availability: 'OFF_DUTY', version: d.version + 1 })
    audit(userId, 'DRIVER_SHIFT_ENDED', 'DRIVER', d.id)
    return driverView(d)
  }, { roles: ['DRIVER'], exact: true }],
  ['get', `${T}/drivers`, ({ query }) => db.drivers.filter((d) => !query.availability || d.availability === query.availability).map(driverView), { roles: FLEET_READ }],
  ['get', `${T}/drivers/:driverId`, ({ params }) => driverView(findOr404(db.drivers, params.driverId, 'Chauffeur')), { roles: FLEET_READ }],
  ['post', `${T}/drivers`, ({ body, userId }) => {
    requireFields(body, ['employeeId'])
    const e = findOr404(db.employees, body.employeeId, 'Employé')
    if (e.role !== 'DRIVER') businessRule('EMPLOYEE_NOT_DRIVER', 'Cet employé n’a pas le rôle chauffeur')
    if (db.drivers.some((d) => d.employeeId === e.id)) fail(409, 'DRIVER_ALREADY_EXISTS', 'Un dossier existe déjà pour cet employé')
    validateCategories(body.licenseCategories)
    const d = {
      id: crypto.randomUUID(), employeeId: e.id, userId: e.userId, firstName: e.firstName, lastName: e.lastName, email: e.email, employeeStatus: e.status,
      agencyId: e.agencyId, licenseNumber: body.licenseNumber ?? null, licenseCategories: body.licenseCategories ?? [], licenseExpiry: body.licenseExpiry ?? null,
      currentVehicleId: null, availability: 'OFF_DUTY', skills: body.skills ?? [], version: 0,
    }
    db.drivers.push(d)
    audit(userId, 'DRIVER_CREATED', 'DRIVER', d.id, e.email)
    return driverView(d)
  }, { roles: ['FLEET_MANAGER'] }],
  ['put', `${T}/drivers/:driverId`, ({ params, body, userId }) => {
    const d = findOr404(db.drivers, params.driverId, 'Chauffeur')
    checkVersion(d, body.version)
    if (body.licenseCategories) validateCategories(body.licenseCategories)
    const categories = body.licenseCategories ?? d.licenseCategories
    const v = db.vehicles.find((x) => x.id === d.currentVehicleId)
    if (v && !canDrive(categories, v.type)) businessRule('LICENSE_CATEGORY_MISMATCH', 'Le véhicule habituel ne serait plus compatible avec ces catégories')
    for (const k of ['licenseNumber', 'licenseCategories', 'licenseExpiry', 'skills']) if (body[k] !== undefined) d[k] = body[k]
    d.version++
    audit(userId, 'DRIVER_UPDATED', 'DRIVER', d.id)
    return driverView(d)
  }, { roles: ['FLEET_MANAGER'] }],
  ['put', `${T}/drivers/:driverId/vehicle`, ({ params, body, userId }) => {
    const d = findOr404(db.drivers, params.driverId, 'Chauffeur')
    if (d.availability !== 'OFF_DUTY') businessRule('DRIVER_ON_DUTY', 'Le véhicule habituel se change hors service')
    if (body.vehicleId) {
      const v = findOr404(db.vehicles, body.vehicleId, 'Véhicule')
      if (!canDrive(d.licenseCategories, v.type)) businessRule('LICENSE_CATEGORY_MISMATCH', 'Catégorie de permis incompatible avec ce véhicule')
    }
    Object.assign(d, { currentVehicleId: body.vehicleId ?? null, version: d.version + 1 })
    audit(userId, 'DRIVER_VEHICLE_ASSIGNED', 'DRIVER', d.id)
    return driverView(d)
  }, { roles: ['FLEET_MANAGER'] }],

  // ----- Dispatch ------------------------------------------------------------------------
  ['get', `${T}/operations/overview`, ({ query }) => {
    const day = query.date || today()
    const ofDay = db.missions.filter((m) => m.scheduledDate === day)
    const missionsByStatus = Object.fromEntries(['PLANNED', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'CANCELLED'].map((s) => [s, ofDay.filter((m) => m.status === s).length]))
    const fleet = db.vehicles.filter((v) => !v.archivedAt)
    const alerts = [...documentAlerts(30), ...licenseAlerts(30)].sort((a, b) => a.daysLeft - b.daysLeft).slice(0, 10)
    return {
      date: day, missionsByStatus,
      missionsToPlan: db.missions.filter((m) => m.status === 'PLANNED' && m.scheduledDate <= day).length,
      fleet: {
        byStatus: Object.fromEntries(['AVAILABLE', 'IN_USE', 'MAINTENANCE', 'OUT_OF_SERVICE'].map((s) => [s, fleet.filter((v) => v.status === s).length])),
        total: fleet.length,
        expiringDocuments: documentAlerts(30).length,
      },
      drivers: {
        byAvailability: Object.fromEntries(['AVAILABLE', 'ON_MISSION', 'OFF_DUTY'].map((s) => [s, db.drivers.filter((d) => d.availability === s).length])),
        total: db.drivers.length,
        expiringLicenses: licenseAlerts(30).length,
      },
      openIncidents: db.incidents.filter((i) => i.status !== 'RESOLVED').length,
      alerts,
    }
  }, { roles: DISPATCH_READ }],
  ['get', `${T}/missions`, ({ query }) => {
    const list = db.missions
      .filter((m) => !query.from || m.scheduledDate >= query.from)
      .filter((m) => !query.to || m.scheduledDate <= query.to)
      .filter((m) => !query.status || m.status === query.status)
      .filter((m) => !query.type || m.type === query.type)
      .filter((m) => !query.agencyId || m.agencyId === query.agencyId)
      .sort((a, b) => (a.scheduledDate + (a.windowStart ?? '')).localeCompare(b.scheduledDate + (b.windowStart ?? '')))
    return page(list, query)
  }, { roles: DISPATCH_READ }],
  ['get', `${T}/missions/:missionId`, ({ params }) => findOr404(db.missions, params.missionId, 'Mission'), { roles: DISPATCH_READ }],
  ['post', `${T}/missions`, ({ body, me, userId }) => {
    requireFields(body, ['type', 'scheduledDate'])
    checkWindow(body)
    const m = {
      id: crypto.randomUUID(), type: body.type, status: 'PLANNED', label: body.label ?? null, agencyId: body.agencyId ?? me.agencyId,
      scheduledDate: body.scheduledDate, windowStart: body.windowStart ?? null, windowEnd: body.windowEnd ?? null, routeOrder: body.routeOrder ?? null,
      transportLegId: body.transportLegId ?? null, failureReason: null, cancelReason: null, parcelCount: 0, assignment: null, history: [],
      createdAt: nowIso(), updatedAt: nowIso(), version: 0,
    }
    db.missions.push(m)
    audit(userId, 'MISSION_CREATED', 'MISSION', m.id, m.label ?? m.type)
    return m
  }, { roles: ['DISPATCHER'] }],
  ['put', `${T}/missions/:missionId/schedule`, ({ params, body, userId }) => {
    const m = findOr404(db.missions, params.missionId, 'Mission')
    requireFields(body, ['scheduledDate'])
    checkVersion(m, body.version)
    if (!['PLANNED', 'ASSIGNED'].includes(m.status)) businessRule('MISSION_NOT_MODIFIABLE', 'Mission démarrée ou terminée : non modifiable')
    checkWindow(body)
    for (const k of ['scheduledDate', 'routeOrder', 'windowStart', 'windowEnd', 'label']) if (body[k] !== undefined) m[k] = body[k]
    Object.assign(m, { updatedAt: nowIso(), version: m.version + 1 })
    audit(userId, 'MISSION_RESCHEDULED', 'MISSION', m.id)
    return m
  }, { roles: ['DISPATCHER'] }],
  ['get', `${T}/shipments`, ({ me, query }) => {
    const matching = operationsBookings(me).filter(b => b.trackingNumber.toLowerCase().includes(String(query.tracking ?? '').trim().toLowerCase()))
      .sort((a, b) => b.confirmedAt.localeCompare(a.confirmedAt) || a.shipmentId.localeCompare(b.shipmentId)).map(operationsSummary)
    return page(matching, { page: Math.max(0, Number(query.page ?? 0)), size: Math.max(1, Math.min(100, Number(query.size ?? 20))) })
  }, { roles: ['DISPATCHER'] }],
  ['get', `${T}/shipments/:shipmentId/history`, ({ me, params }) => {
    const booking = operationsBookings(me).find(b => b.shipmentId === params.shipmentId)
    if (!booking) notFound('Expedition')
    return operationalHistory(booking, me)
  }, { roles: ['DISPATCHER'] }],
  ['get', `${T}/missions/:missionId/pickup-proofs/:proofId`, ({ me, params }) => dispatcherHistoryProof(me, params, ['RECOVERY_PHOTO', 'RECOVERY_SIGNATURE', 'DAMAGE_PHOTO']), { roles: ['DISPATCHER'] }],
  ['get', `${T}/missions/:missionId/delivery-signatures/:proofId`, ({ me, params }) => dispatcherHistoryProof(me, params, ['DELIVERY_SIGNATURE']), { roles: ['DISPATCHER'] }],
  ['get', `${T}/delivery-failures`, ({ me, query }) => page(deliveryFailureQueue(me), query), { roles: ['DISPATCHER'] }],
  ['post', `${T}/missions/:missionId/retry-delivery`, ({ params, body, me, userId }) => retryDelivery(params.missionId, body, me, userId), { roles: ['DISPATCHER'], status: 201 }],
  ['get', `${T}/missions/:missionId/delivery-failure-photos/:proofId`, ({ params, me }) => {
    const m = scopedMission(params.missionId, me)
    const proof = pickupProofs.get(params.proofId)
    if (!proof || proof.missionId !== m.id || proof.kind !== 'DELIVERY_FAILURE_PHOTO' || deliveryFailureDetails.get(m.id)?.photoId !== proof.id) notFound('Photo')
    return proof.file
  }, { roles: ['DISPATCHER'] }],
  ['post', `${T}/missions/:missionId/plan-delivery`, ({ params, body, me, userId }) => planDelivery(params.missionId, body, me, userId), { roles: ['DISPATCHER'], status: 201 }],
  ['post', `${T}/missions/:missionId/assign`, ({ params, body, me, userId }) => assign(params.missionId, body, me, userId), { roles: ['DISPATCHER'] }],
  ['post', `${T}/missions/:missionId/cancel`, ({ params, body, me, userId }) => {
    const m = scopedMission(params.missionId, me)
    requireFields(body, ['reason'])
    if (linkedPickup(m)) {
      if (m.status === 'CANCELLED') {
        if (m.cancelReason === body.reason.trim()) return m
        fail(409, 'PICKUP_CANCEL_CONFLICT', 'Collecte deja annulee')
      }
      pickupBooking(m)
    }
    if (!body.reason?.trim()) businessRule('REASON_REQUIRED', 'Le motif d’annulation est obligatoire')
    transition(m, ['PLANNED', 'ASSIGNED'], 'CANCELLED')
    if (m.assignment) {
      if (linkedPickup(m)) notifyPickup(m, m.assignment, 'PICKUP_CANCELLED')
      m.history.push({ ...m.assignment, status: 'REVOKED' })
      m.assignment = null
    }
    m.cancelReason = body.reason.trim()
    audit(userId, 'MISSION_CANCELLED', 'MISSION', m.id, body.reason)
    return m
  }, { roles: ['DISPATCHER'] }],

  // ----- Missions du chauffeur ------------------------------------------------------------
  ['get', `${T}/dispatch-notifications`, ({ me }) => pickupNotifications
    .filter((n) => n.recipientEmployeeId === me.id)
    .slice(0, 50).map(({ recipientEmployeeId: _recipient, assignmentId: _assignment, ...n }) => n), { roles: ['DISPATCHER'] }],
  ['get', `${T}/my-missions/:missionId/pickup-contact`, ({ me, params }) => {
    const m = findOr404(db.missions, params.missionId, 'Mission')
    if (m.assignment?.driverId !== myDriver(me).id || m.status !== 'IN_PROGRESS' || !linkedPickup(m)) notFound('Contact')
    const b = pickupBooking(m)
    const org = db.b2b.organizations.find((o) => o.id === b.organizationId)
    if (!org?.billingAddress) notFound('Contact')
    const { contactName, contactPhone, line1, line2, city, postalCode, countryCode } = org.billingAddress
    return { contactName, contactPhone, line1, line2, city, postalCode, countryCode }
  }, { roles: ['DRIVER'], exact: true }],
  ['get', `${T}/my-mission-notifications`, ({ me }) => pickupNotifications
    .filter((n) => n.recipientEmployeeId === me.id)
    .slice(0, 50).map(({ recipientEmployeeId: _recipient, assignmentId: _assignment, ...n }) => n), { roles: ['DRIVER'], exact: true }],
  ['get', `${T}/my-missions`, ({ me, query }) => {
    const d = myDriver(me)
    const from = query.from || today()
    const to = query.to || from
    return db.missions.filter((m) => m.assignment?.driverId === d.id && m.scheduledDate >= from && m.scheduledDate <= to)
  }, { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/pickup-scan`, ({ me, params, body }) => {
    const { m } = activePickup(me, params.missionId)
    const b = verifyPickup(m, body)
    return { matched: true, parcelId: b.parcelId, condition: body.condition, damagePhotoRequired: body.condition === 'DAMAGED' }
  }, { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/pickup-proofs`, ({ me, params, body }) => {
    const { m } = activePickup(me, params.missionId)
    const kind = body.get?.('kind'), file = body.get?.('file')
    if (!['RECOVERY_PHOTO', 'RECOVERY_SIGNATURE', 'DAMAGE_PHOTO'].includes(kind) ||
      !file || !['image/png', 'image/jpeg'].includes(file.type) || !file.size || file.size > 5 * 1024 * 1024)
      businessRule('INVALID_PICKUP_PROOF', 'Image JPEG ou PNG valide requise')
    if ([...pickupProofs.values()].filter(p => p.assignmentId === m.assignment.id).length >= 10)
      businessRule('PICKUP_PROOF_LIMIT', 'Limite de preuves atteinte')
    const proof = { id: crypto.randomUUID(), missionId: m.id, assignmentId: m.assignment.id, owner: me.id, kind, file }
    pickupProofs.set(proof.id, proof)
    return { id: proof.id, kind, contentType: file.type, sizeBytes: file.size }
  }, { roles: ['DRIVER'], exact: true, status: 201 }],
  ['post', `${T}/my-missions/:missionId/confirm-pickup`, ({ me, params, body, headers, userId }) =>
    confirmPickup(me, params.missionId, body, headers, userId), { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/scan-load`, ({ me, params, body, headers, userId }) =>
    scanLoad(me, params.missionId, body, headers, userId), { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/depart-delivery`, ({ me, params, body, headers, userId }) =>
    deliveryCommand(me, params.missionId, body, headers, userId, false), { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/confirm-delivery`, ({ me, params, body, headers, userId }) =>
    deliveryCommand(me, params.missionId, body, headers, userId, true), { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/fail-delivery`, ({ me, params, body, headers, userId }) =>
    failDeliveryCommand(me, params.missionId, body, headers, userId), { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/delivery-failure-photos`, ({ me, params, body }) => {
    const { m } = deliveryScope(me, params.missionId)
    if (!m.deliveryDepartedAt) fail(409, 'DELIVERY_NOT_DEPARTED', 'Depart obligatoire')
    const file = body.get?.('file')
    if (!file || !['image/png', 'image/jpeg'].includes(file.type) || !file.size || file.size > 5 * 1024 * 1024)
      businessRule('INVALID_DELIVERY_FAILURE_PHOTO', 'Photo invalide')
    if ([...pickupProofs.values()].filter(p => p.assignmentId === m.assignment.id).length >= 10)
      businessRule('DELIVERY_PROOF_LIMIT', 'Limite de preuves atteinte')
    const proof = { id: crypto.randomUUID(), missionId: m.id, assignmentId: m.assignment.id, owner: me.id, kind: 'DELIVERY_FAILURE_PHOTO', file }
    pickupProofs.set(proof.id, proof)
    return { id: proof.id, kind: proof.kind, contentType: file.type, sizeBytes: file.size }
  }, { roles: ['DRIVER'], exact: true, status: 201 }],
  ['get', `${T}/my-missions/:missionId/delivery-failure-photos/:proofId`, ({ me, params }) => {
    const { m } = deliveryScope(me, params.missionId, true)
    const proof = pickupProofs.get(params.proofId)
    if (!proof || proof.kind !== 'DELIVERY_FAILURE_PHOTO' || proof.missionId !== m.id || proof.owner !== me.id || proof.assignmentId !== m.assignment.id) notFound('Photo')
    return proof.file
  }, { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/delivery-signatures`, ({ me, params, body }) => {
    const { m } = deliveryScope(me, params.missionId)
    if (!m.deliveryDepartedAt) fail(409, 'DELIVERY_NOT_DEPARTED', 'Depart obligatoire')
    const file = body.get?.('file')
    if (!file || !['image/png', 'image/jpeg'].includes(file.type) || !file.size || file.size > 5 * 1024 * 1024)
      businessRule('INVALID_DELIVERY_SIGNATURE', 'Image valide requise')
    if ([...pickupProofs.values()].filter(p => p.assignmentId === m.assignment.id).length >= 10)
      businessRule('DELIVERY_PROOF_LIMIT', 'Limite de preuves atteinte')
    const proof = { id: crypto.randomUUID(), missionId: m.id, assignmentId: m.assignment.id, owner: me.id, kind: 'DELIVERY_SIGNATURE', file }
    pickupProofs.set(proof.id, proof)
    return { id: proof.id, kind: proof.kind, contentType: file.type, sizeBytes: file.size }
  }, { roles: ['DRIVER'], exact: true, status: 201 }],
  ['get', `${T}/my-missions/:missionId/delivery-signatures/:proofId`, ({ me, params }) => {
    const { m } = deliveryScope(me, params.missionId, true)
    const proof = pickupProofs.get(params.proofId)
    if (!proof || proof.kind !== 'DELIVERY_SIGNATURE' || proof.missionId !== m.id || proof.assignmentId !== m.assignment.id || proof.owner !== me.id) notFound('Signature')
    return proof.file
  }, { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/:action`, ({ me, params, body, userId, headers }) => driverAction(me, params.missionId, params.action, body, userId, headers), { roles: ['DRIVER'], exact: true }],

  // ----- Incidents ------------------------------------------------------------------------
  ['get', `${T}/incidents`, ({ query, me }) => {
    const list = db.incidents
      .filter((i) => me.role !== 'DRIVER' || i.reportedByEmployeeId === me.id)
      .filter((i) => !query.status || i.status === query.status)
      .filter((i) => !query.type || i.type === query.type)
      .filter((i) => !query.vehicleId || i.vehicleId === query.vehicleId)
      .filter((i) => !query.missionId || i.missionId === query.missionId)
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
    return page(list, query)
  }, { roles: [] }],
  ['get', `${T}/incidents/:incidentId`, ({ params }) => findOr404(db.incidents, params.incidentId, 'Incident'), { roles: [] }],
  ['post', `${T}/incidents`, ({ body, me, userId }) => {
    requireFields(body, ['type', 'description'])
    if (body.vehicleId) findOr404(db.vehicles, body.vehicleId, 'Véhicule')
    if (body.missionId) findOr404(db.missions, body.missionId, 'Mission')
    const i = { id: crypto.randomUUID(), status: 'OPEN', vehicleId: null, missionId: null, shipmentId: null, evidenceUrls: [], ...body, reportedByEmployeeId: me.id, createdAt: nowIso(), escalatedAt: null, resolvedAt: null, resolutionNote: null }
    db.incidents.unshift(i)
    // Panne ou accident sur un véhicule : il passe hors service (US-FLT-05).
    if (i.vehicleId && ['BREAKDOWN', 'ACCIDENT'].includes(i.type)) {
      const v = db.vehicles.find((x) => x.id === i.vehicleId)
      Object.assign(v, { status: 'OUT_OF_SERVICE', version: v.version + 1 })
    }
    audit(userId, 'INCIDENT_REPORTED', 'INCIDENT', i.id, i.type)
    return i
  }, { roles: ['DISPATCHER', 'AGENT', 'FLEET_MANAGER', 'DRIVER'] }],
  ['post', `${T}/incidents/:incidentId/escalate`, ({ params, userId }) => {
    const i = findOr404(db.incidents, params.incidentId, 'Incident')
    if (i.status !== 'OPEN') fail(409, 'INVALID_TRANSITION', 'Seul un incident ouvert peut être escaladé')
    Object.assign(i, { status: 'ESCALATED', escalatedAt: nowIso() })
    audit(userId, 'INCIDENT_ESCALATED', 'INCIDENT', i.id)
    return i
  }, { roles: ['DISPATCHER'] }],
  ['post', `${T}/incidents/:incidentId/resolve`, ({ params, body, me, userId }) => {
    const i = findOr404(db.incidents, params.incidentId, 'Incident')
    if (!body.note?.trim()) businessRule('RESOLUTION_NOTE_REQUIRED', 'La note de résolution est obligatoire')
    if (me.role === 'FLEET_MANAGER' && !['BREAKDOWN', 'ACCIDENT'].includes(i.type)) fail(403, 'FORBIDDEN', 'Le responsable flotte ne résout que les pannes et accidents')
    if (i.status === 'RESOLVED') fail(409, 'INVALID_TRANSITION', 'Incident déjà résolu')
    Object.assign(i, { status: 'RESOLVED', resolvedAt: nowIso(), resolutionNote: body.note })
    audit(userId, 'INCIDENT_RESOLVED', 'INCIDENT', i.id)
    return i
  }, { roles: ['DISPATCHER', 'FLEET_MANAGER'] }],

  // ----- Abonnement et audit ----------------------------------------------------------------
  ['get', `${T}/subscription/usage`, () => usage(), { roles: ['ACCOUNTANT'] }],
  ['get', `${T}/audit-events`, ({ query }) => page(db.audit.filter((a) => !query.action || a.action === query.action), query), { roles: ['ADMIN'] }],
]

// ---------------------------------------------------------------------------- règles métier
/** Vue publique d'un utilisateur : le mot de passe ne sort jamais de l'API. */
function publicUser(u) {
  // oxlint-disable-next-line no-unused-vars
  const { password, ...rest } = u
  return rest
}

function createSite(kind, body, userId) {
  requireFields(body, ['name', 'code'])
  if (!body.address?.line1 || !body.address?.city) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { 'address.line1': 'ne doit pas être vide', 'address.city': 'ne doit pas être vide' } })
  const code = body.code.trim().toUpperCase()
  if (sites().some((s) => s.code === code)) fail(409, 'CONFLICT', `Le code ${code} est déjà utilisé`)
  const s = { id: crypto.randomUUID(), kind, name: body.name, code, address: { countryCode: 'MA', ...body.address }, relayPoint: kind === 'AGENCY' && !!body.relayPoint, capacityM3: kind === 'HUB' ? body.capacityM3 ?? null : null, status: 'ACTIVE' }
  ;(kind === 'HUB' ? db.hubs : db.agencies).push(s)
  audit(userId, kind === 'HUB' ? 'HUB_OPENED' : 'AGENCY_OPENED', kind, s.id, code)
  return s
}

function closeSite(list, siteId, userId) {
  const s = findOr404(list, siteId, 'Site')
  if (s.status === 'CLOSED') fail(409, 'INVALID_TRANSITION', 'Site déjà fermé')
  // US-ADM-03 CA3 : refus si des missions planifiées y démarrent.
  if (db.missions.some((m) => m.agencyId === s.id && ['PLANNED', 'ASSIGNED', 'IN_PROGRESS'].includes(m.status))) {
    businessRule('BUSINESS_RULE', 'Des missions planifiées démarrent encore de ce site')
  }
  s.status = 'CLOSED'
  audit(userId, 'SITE_CLOSED', s.kind, s.id, s.code)
  return s
}

function validateCategories(categories = []) {
  const bad = categories.filter((c) => !LICENSE_CATEGORIES.includes(c))
  if (bad.length) businessRule('INVALID_LICENSE_CATEGORY', `Catégorie inconnue : ${bad.join(', ')}`)
}

function checkWindow(body) {
  if (body.windowStart && body.windowEnd && body.windowEnd < body.windowStart) businessRule('INVALID_TIME_WINDOW', 'La fin du créneau précède son début')
}

function myDriver(me) {
  return db.drivers.find((d) => d.employeeId === me.id) ?? notFound('Dossier chauffeur')
}

/** US-DSP-04 : contrôles bloquants de l'affectation, dans l'ordre du DispatchService. */
function linkedPickup(m) {
  return m.type === 'PICKUP' && m.parcelCount > 0 && !!m.transportLegId
}

function scopedMission(id, me) {
  const m = findOr404(db.missions, id, 'Mission')
  if (me.role === 'DISPATCHER' && me.agencyId && m.agencyId !== me.agencyId) notFound('Mission')
  return m
}

function pickupBooking(m) {
  const b = db.market.bookings.find((b) => (m.parcelIds ?? []).includes(b.parcelId) && b.transportLegId === m.transportLegId)
  if (!b || !['CREATED', 'READY_FOR_PICKUP'].includes(b.shipmentStatus ?? 'CREATED')) {
    fail(409, 'PICKUP_NOT_AVAILABLE', 'Collecte indisponible')
  }
  return b
}

function notifyDispatcher(m, assignment, templateCode) {
  if (!assignment.assignedByEmployeeId || pickupNotifications.some((n) => n.assignmentId === assignment.id && n.templateCode === templateCode)) return
  pickupNotifications.unshift({ id: crypto.randomUUID(), recipientEmployeeId: assignment.assignedByEmployeeId,
    assignmentId: assignment.id, missionId: m.id, templateCode, createdAt: nowIso(), ...(['PICKUP_FAILED', 'DELIVERY_FAILED'].includes(templateCode) ? { failureReason: m.failureReason } : {}) })
}

function notifyPickup(m, assignment, templateCode) {
  const d = db.drivers.find((d) => d.id === assignment.driverId)
  if (!d || pickupNotifications.some((n) => n.assignmentId === assignment.id && n.templateCode === templateCode)) return
  pickupNotifications.unshift({ id: crypto.randomUUID(), recipientEmployeeId: d.employeeId,
    assignmentId: assignment.id, missionId: m.id, templateCode, createdAt: nowIso(), ...(templateCode === 'PICKUP_FAILED' ? { failureReason: m.failureReason } : {}) })
}

function linkedDelivery(m) {
  return m.type === 'DELIVERY' && m.parcelCount > 0 && !!m.transportLegId
}

function operationsBookings(me) {
  return db.market.bookings.filter(b => b.tenantId === db.profile.tenantId && b.status === 'CONFIRMED' && b.trackingNumber &&
    (me.role !== 'DISPATCHER' || !me.agencyId || b.agencyId === me.agencyId))
}

function customerTrackingBookings(userId) {
  const c = db.b2b.customers.find(x => x.userId === userId) ?? notFound('Client')
  if (c.membershipStatus !== 'ACTIVE') fail(403, 'MEMBERSHIP_REVOKED', 'Accès révoqué')
  return db.market.bookings.filter(b => b.organizationId === c.organizationId && b.status === 'CONFIRMED' && b.shipmentId && b.trackingNumber)
}

function limitPublicTracking() {
  const now = Date.now()
  while (publicTrackingHits.length && publicTrackingHits[0] <= now - 60_000) publicTrackingHits.shift()
  if (publicTrackingHits.length >= 20) fail(429, 'TRACKING_RATE_LIMITED', 'Trop de recherches', { retryAfter: Math.ceil((publicTrackingHits[0] + 60_000 - now) / 1000) })
  publicTrackingHits.push(now)
}

function newGuestToken() {
  return btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))).replaceAll('+', '-').replaceAll('/', '_').replace(/=+$/, '')
}

function guestLinkView(b) {
  const revoked = Boolean(b.guestTrackingRevokedAt)
  const terminal = ['DELIVERED', 'RETURNED', 'LOST', 'CANCELLED'].includes(b.shipmentStatus)
  const finalAt = customerVisibleFacts(b).findLast(e => e.type === 'DELIVERED')?.occurredAt ?? b.guestTrackingFinalAt
  const expiresAt = terminal && finalAt ? new Date(Date.parse(finalAt) + 30 * 86_400_000).toISOString() : null
  const active = !revoked && Boolean(b.trackingNumber) && (!terminal || (!!expiresAt && Date.now() < Date.parse(expiresAt)))
  return { revoked, active, expiresAt, url: active ? `/marketplace/guest-tracking#token=${b.guestTrackingToken}` : null }
}

function customerVisibleFacts(b) {
  const types = new Set(['SCAN_PICKUP', 'SCAN_LOAD', 'SCAN_UNLOAD', 'HANDOVER', 'OUT_FOR_DELIVERY', 'DELIVERED', 'FAILED', 'CUSTOMS', 'EXCEPTION'])
  return operationalFacts.filter(f => f.shipmentId === b.shipmentId && types.has(f.event.type))
    .map(f => f.event).sort((a, z) => a.occurredAt.localeCompare(z.occurredAt) || a.receivedAt.localeCompare(z.receivedAt) || a.id.localeCompare(z.id))
    .map(e => ({ type: e.type, occurredAt: e.occurredAt, city: (e.type === 'SCAN_PICKUP' ? b.originCity : e.type === 'DELIVERED' ? b.destinationCity : null) || null }))
}

function operationsSummary(b) {
  return { id: b.shipmentId, trackingNumber: b.trackingNumber, status: b.shipmentStatus ?? 'CREATED', agencyId: b.agencyId ?? null,
    originCity: b.originCity ?? null, destinationCity: b.destinationCity ?? null, parcelCount: 1,
    createdAt: b.confirmedAt, updatedAt: b.shipmentUpdatedAt ?? b.confirmedAt }
}

function dispatcherHistoryProof(me, params, kinds) {
  const m = scopedMission(params.missionId, me)
  const proof = pickupProofs.get(params.proofId)
  if (!proof || proof.missionId !== m.id || !kinds.includes(proof.kind)) notFound('Preuve')
  return proof.file
}

function recordOperationalFact(m, b, me, type, result, { condition = null, reason = null, comment = null, proofIds = [] } = {}) {
  const actor = db.employees.find(e => e.id === me.id)
  const proofs = proofIds.filter(Boolean).map(id => {
    const proof = pickupProofs.get(id)
    return { id, kind: proof.kind, contentType: proof.file.type, sizeBytes: proof.file.size }
  })
  operationalFacts.push({ shipmentId: b.shipmentId, event: {
    id: result.trackingEventId, type, source: 'DRIVER_APP', occurredAt: result.occurredAt, receivedAt: result.receivedAt,
    missionId: m.id, parcelId: b.parcelId, transportLegId: m.transportLegId, actorEmployeeId: me.id,
    actorName: actor ? `${actor.firstName} ${actor.lastName}` : null, condition, reason, comment, proofs,
  } })
  b.shipmentUpdatedAt = result.receivedAt
}

function operationalHistory(b, me) {
  const missions = db.missions.filter(m => ((m.parcelIds ?? []).includes(b.parcelId) || (b.transportLegId && m.transportLegId === b.transportLegId))
    && (me.role !== 'DISPATCHER' || !me.agencyId || m.agencyId === me.agencyId))
    .sort((a, z) => a.scheduledDate.localeCompare(z.scheduledDate) || a.createdAt.localeCompare(z.createdAt) || a.id.localeCompare(z.id))
    .map(m => ({ ...m, history: [...m.history, ...(m.assignment ? [m.assignment] : [])] }))
  const visibleIds = new Set(missions.map(m => m.id))
  const events = operationalFacts.filter(f => f.shipmentId === b.shipmentId &&
    (!me.agencyId || me.role !== 'DISPATCHER' || !f.event.missionId || visibleIds.has(f.event.missionId)))
    .map(f => f.event).sort((a, z) => a.occurredAt.localeCompare(z.occurredAt) || a.receivedAt.localeCompare(z.receivedAt) || a.id.localeCompare(z.id))
  return { shipment: operationsSummary(b), parcels: [{ id: b.parcelId, barcode: b.trackingNumber + '-1', status: b.shipmentStatus ?? 'CREATED' }],
    segments: b.transportLegId ? [{ id: b.transportLegId, sequence: 1, transportMode: b.transportMode, status: b.legStatus ?? 'PLANNED',
      plannedDeparture: b.legPlannedDeparture ?? null, plannedArrival: b.legPlannedArrival ?? null,
      actualDeparture: b.legActualDeparture ?? null, actualArrival: b.legActualArrival ?? null }] : [], missions, events }
}

function deliveryBooking(m, required = 'PICKED_UP') {
  const b = db.market.bookings.find(b => (m.parcelIds ?? []).includes(b.parcelId) && b.transportLegId === m.transportLegId)
  if (!b || b.shipmentStatus !== required) fail(409, 'DELIVERY_NOT_PLANNABLE', 'Colis non collecté')
  return b
}

function planDelivery(sourceId, body, me, userId) {
  const source = scopedMission(sourceId, me)
  checkVersion(source, body.version)
  if (!linkedPickup(source) || source.status !== 'COMPLETED' || source.assignment?.status !== 'ACCEPTED')
    fail(409, 'DELIVERY_NOT_PLANNABLE', 'Collecte non confirmée')
  const b = deliveryBooking(source)
  if (db.missions.some(m => linkedDelivery(m) && m.parcelIds.includes(b.parcelId) && ['PLANNED', 'ASSIGNED', 'IN_PROGRESS'].includes(m.status)))
    fail(409, 'DELIVERY_ALREADY_PLANNED', 'Livraison déjà active')
  requireFields(body, ['scheduledDate', 'version'])
  if (body.scheduledDate < source.scheduledDate) businessRule('DELIVERY_DATE_INVALID', 'Date antérieure à la collecte')
  if (!!body.windowStart !== !!body.windowEnd || (body.windowStart && body.windowStart >= body.windowEnd))
    businessRule('INVALID_TIME_WINDOW', 'Créneau incompatible')
  const m = { id: crypto.randomUUID(), type: 'DELIVERY', status: 'PLANNED', label: source.label,
    agencyId: source.agencyId, scheduledDate: body.scheduledDate, windowStart: body.windowStart ?? null, windowEnd: body.windowEnd ?? null,
    routeOrder: null, transportLegId: source.transportLegId, parcelCount: 1, parcelIds: [...source.parcelIds],
    assignment: null, history: [], failureReason: null, cancelReason: null, version: 0, createdAt: nowIso(), updatedAt: nowIso() }
  db.missions.push(m)
  try {
    return assign(m.id, { driverId: source.assignment.driverId, vehicleId: source.assignment.vehicleId, version: m.version }, me, userId)
  } catch (e) {
    db.missions.splice(db.missions.indexOf(m), 1)
    throw e
  }
}

function deliveriesFor(source) {
  return db.missions.filter(m => linkedDelivery(m) && m.transportLegId === source.transportLegId && m.parcelIds.some(id => source.parcelIds.includes(id)))
}

function deliveryFailureQueue(me) {
  return db.missions.filter(m => linkedDelivery(m) && m.status === 'FAILED' && deliveryFailureDetails.has(m.id) &&
    (me.role !== 'DISPATCHER' || !me.agencyId || m.agencyId === me.agencyId)).flatMap(m => {
    const b = db.market.bookings.find(b => b.parcelId === m.parcelIds[0] && b.shipmentStatus === 'DELIVERY_FAILED')
    if (!b) return []
    const attempts = deliveriesFor(m).filter(x => x.deliveryDepartedAt)
    if (attempts.some(x => x.deliveryDepartedAt > m.deliveryDepartedAt)) return []
    const activeRetry = deliveriesFor(m).some(x => ['PLANNED', 'ASSIGNED', 'IN_PROGRESS'].includes(x.status))
    const maxAttempts = b.maxDeliveryAttempts ?? 3
    const details = deliveryFailureDetails.get(m.id)
    return [{ missionId: m.id, version: m.version, shipmentId: b.shipmentId, parcelId: b.parcelId, agencyId: m.agencyId,
      trackingNumber: b.trackingNumber, failedAt: details.failedAt, reason: m.failureReason, comment: details.comment, photoId: details.photoId,
      attempts: attempts.length, maxAttempts, activeRetry, decisionRequired: attempts.length >= maxAttempts, canRetry: !activeRetry && attempts.length < maxAttempts }]
  }).sort((a, b) => b.failedAt.localeCompare(a.failedAt))
}

function retryDelivery(sourceId, body, me, userId) {
  const source = scopedMission(sourceId, me)
  checkVersion(source, body.version)
  if (!linkedDelivery(source) || source.status !== 'FAILED' || !deliveryFailureDetails.has(source.id)) fail(409, 'DELIVERY_RETRY_INVALID', 'Echec confirme requis')
  const b = deliveryBooking(source, 'DELIVERY_FAILED')
  const missions = deliveriesFor(source)
  if (missions.some(m => m.deliveryDepartedAt > source.deliveryDepartedAt)) fail(409, 'DELIVERY_RETRY_STALE', 'Dernier echec requis')
  if (missions.filter(m => m.deliveryDepartedAt).length >= (b.maxDeliveryAttempts ?? 3)) fail(409, 'DELIVERY_ATTEMPT_LIMIT', 'Plafond atteint')
  if (missions.some(m => ['PLANNED', 'ASSIGNED', 'IN_PROGRESS'].includes(m.status))) fail(409, 'DELIVERY_ALREADY_PLANNED', 'Livraison active')
  requireFields(body, ['scheduledDate', 'version', 'driverId', 'vehicleId'])
  if (body.scheduledDate < source.scheduledDate || body.scheduledDate < today()) businessRule('DELIVERY_DATE_INVALID', 'Date invalide')
  checkWindow(body)
  const m = { id: crypto.randomUUID(), type: 'DELIVERY', status: 'PLANNED', label: source.label,
    agencyId: source.agencyId, scheduledDate: body.scheduledDate, windowStart: body.windowStart ?? null, windowEnd: body.windowEnd ?? null,
    routeOrder: null, transportLegId: source.transportLegId, parcelCount: 1, parcelIds: [...source.parcelIds],
    retryOfMissionId: source.id, assignment: null, history: [], failureReason: null, cancelReason: null, version: 0, createdAt: nowIso(), updatedAt: nowIso() }
  db.missions.push(m)
  try { return assign(m.id, { driverId: body.driverId, vehicleId: body.vehicleId, version: m.version }, me, userId) }
  catch (e) { db.missions.splice(db.missions.indexOf(m), 1); throw e }
}

function assign(missionId, body, me, userId) {
  requireFields(body, ['driverId'])
  const m = scopedMission(missionId, me)
  const pickup = linkedPickup(m) ? pickupBooking(m) : linkedDelivery(m) ? deliveryBooking(m, m.retryOfMissionId ? 'DELIVERY_FAILED' : 'PICKED_UP') : null
  const original = linkedDelivery(m) && !m.retryOfMissionId && (m.history[0] ?? m.assignment)
  if (original && (original.driverId !== body.driverId || original.vehicleId !== body.vehicleId)) businessRule('DELIVERY_RESOURCE_MISMATCH', 'Ressources initiales requises')
  if (pickup && body.directAcceptance) businessRule('DRIVER_ACCEPTANCE_REQUIRED', 'Le chauffeur doit accepter')
  checkVersion(m, body.version)
  if (!['PLANNED', 'ASSIGNED'].includes(m.status)) businessRule('MISSION_NOT_MODIFIABLE', 'Mission démarrée ou terminée')
  const d = findOr404(db.drivers, body.driverId, 'Chauffeur')
  const vehicleId = body.vehicleId ?? d.currentVehicleId
  if (!vehicleId) businessRule('VEHICLE_REQUIRED', 'Choisissez un véhicule (le chauffeur n’a pas de véhicule habituel)')
  const v = vehicleView(findOr404(db.vehicles, vehicleId, 'Véhicule'))
  if ((v.insuranceExpiry && v.insuranceExpiry < m.scheduledDate) || (v.inspectionExpiry && v.inspectionExpiry < m.scheduledDate)
    || ['MAINTENANCE', 'OUT_OF_SERVICE'].includes(v.status) || v.archivedAt) businessRule('VEHICLE_NOT_ASSIGNABLE', 'Vehicule indisponible')
  if (!d.licenseExpiry || d.licenseExpiry < m.scheduledDate) businessRule('LICENSE_EXPIRED', 'Permis invalide')
  if (!canDrive(d.licenseCategories, v.type)) businessRule('LICENSE_CATEGORY_MISMATCH', 'Categorie incompatible')
  if (pickup) {
    const e = db.employees.find((e) => e.id === d.employeeId)
    if ((me.role === 'DISPATCHER' && me.agencyId && (e?.agencyId !== me.agencyId || v.agencyId !== me.agencyId)) || (m.retryOfMissionId && (e?.agencyId !== m.agencyId || v.agencyId !== m.agencyId))) notFound('Ressource')
    if (e?.status !== 'ACTIVE' || d.availability !== 'AVAILABLE') businessRule('DRIVER_NOT_AVAILABLE', 'Chauffeur indisponible')
    if (v.status !== 'AVAILABLE' && !(v.status === 'IN_USE' && v.id === d.currentVehicleId)) businessRule('VEHICLE_NOT_ASSIGNABLE', 'Vehicule indisponible')
    if ((pickup.fragile && !d.skills?.includes('FRAGILE')) || (pickup.regulated && !d.skills?.includes('ADR'))) businessRule('DRIVER_SKILL_REQUIRED', 'Competence requise')
    const volume = [pickup.lengthCm, pickup.widthCm, pickup.heightCm].every((n) => n != null)
      ? pickup.lengthCm * pickup.widthCm * pickup.heightCm / 1_000_000 : 0
    if (pickup.weightKg > v.maxWeightKg || volume > v.maxVolumeM3) businessRule('VEHICLE_CAPACITY_EXCEEDED', 'Capacite insuffisante')
  }
  const overlap = (x) =>
    x.id !== m.id && x.scheduledDate === m.scheduledDate && ['PLANNED', 'ASSIGNED', 'IN_PROGRESS'].includes(x.status)
    && ['PROPOSED', 'ACCEPTED'].includes(x.assignment?.status)
    && (x.assignment.driverId === d.id || x.assignment.vehicleId === v.id)
    && (!m.windowStart || !m.windowEnd || !x.windowStart || !x.windowEnd || (m.windowStart < x.windowEnd && x.windowStart < m.windowEnd))
  if (db.missions.some(overlap)) fail(409, 'ASSIGNMENT_CONFLICT', 'Conflit de creneau')
  if (pickup && m.assignment && m.assignment.driverId !== d.id) notifyPickup(m, m.assignment, 'PICKUP_REVOKED')
  if (m.assignment) m.history.push({ ...m.assignment, status: 'REVOKED' })
  m.assignment = {
    id: crypto.randomUUID(), driverId: d.id, driverName: `${d.firstName} ${d.lastName}`, vehicleId: v.id, vehiclePlate: v.plateNumber,
    status: body.directAcceptance ? 'ACCEPTED' : 'PROPOSED', assignedByEmployeeId: me.id, assignedAt: nowIso(), respondedAt: body.directAcceptance ? nowIso() : null, declineReason: null,
  }
  // Mission ASSIGNED seulement quand l'affectation est acceptée (directement ou par le chauffeur).
  Object.assign(m, { status: body.directAcceptance ? 'ASSIGNED' : 'PLANNED', updatedAt: nowIso(), version: m.version + 1 })
  if (pickup) notifyPickup(m, m.assignment, linkedDelivery(m) ? 'DELIVERY_PROPOSED' : 'PICKUP_PROPOSED')
  audit(userId, 'DRIVER_ASSIGNED', 'MISSION', m.id, `${d.firstName} ${d.lastName} / ${v.plateNumber}`)
  return m
}

function activePickup(me, missionId, allowCompleted = false) {
  const d = myDriver(me)
  const m = findOr404(db.missions, missionId, 'Mission')
  if (m.assignment?.driverId !== d.id || !linkedPickup(m)) notFound('Mission')
  if (allowCompleted && m.status === 'COMPLETED') return { m, d }
  if (m.assignment.status !== 'ACCEPTED' || m.status !== 'IN_PROGRESS' || d.availability !== 'ON_MISSION')
    fail(409, 'PICKUP_NOT_ACTIVE', 'Collecte non active')
  return { m, d }
}

function verifyPickup(m, body) {
  const b = pickupBooking(m)
  if (b.shipmentStatus !== 'READY_FOR_PICKUP') fail(409, 'PICKUP_NOT_READY', 'Colis non prêt')
  if (body.barcode !== b.trackingNumber + '-1') businessRule('PICKUP_BARCODE_MISMATCH', 'Code colis incorrect')
  if (!['GOOD', 'DAMAGED'].includes(body.condition)) businessRule('INVALID_CONDITION', 'État du colis requis')
  return b
}

function confirmPickup(me, missionId, body, headers, userId) {
  const { m, d } = activePickup(me, missionId, true)
  const key = headers?.get?.('Idempotency-Key') ?? Object.entries(headers ?? {}).find(([k]) => k.toLowerCase() === 'idempotency-key')?.[1]
  if (!key) fail(400, 'VALIDATION_ERROR', 'Clé idempotence requise')
  const scopedKey = me.id + ':' + key
  const fingerprint = JSON.stringify([m.id, m.assignment.id, body.barcode, body.condition, body.recoveryProofId, body.damagePhotoId ?? null, body.occurredAt])
  const previous = pickupConfirmations.get(scopedKey)
  if (previous) {
    if (previous.fingerprint !== fingerprint) businessRule('IDEMPOTENCY_CONFLICT', 'Contenu différent')
    return previous.result
  }
  if (m.status !== 'IN_PROGRESS') fail(409, 'PICKUP_NOT_ACTIVE', 'Collecte non active')
  const b = verifyPickup(m, body)
  if (!body.recoveryProofId || (body.condition === 'DAMAGED' && !body.damagePhotoId))
    businessRule('PICKUP_PROOF_REQUIRED', 'Preuve obligatoire')
  const check = (id, kinds) => {
    const proof = pickupProofs.get(id)
    if (!proof || proof.owner !== me.id || proof.missionId !== m.id || proof.assignmentId !== m.assignment.id) notFound('Preuve')
    if (!kinds.includes(proof.kind)) businessRule('INVALID_PICKUP_PROOF', 'Type de preuve incorrect')
  }
  check(body.recoveryProofId, ['RECOVERY_SIGNATURE', 'RECOVERY_PHOTO'])
  if (body.damagePhotoId) check(body.damagePhotoId, ['DAMAGE_PHOTO'])
  if (!body.occurredAt || !Number.isFinite(Date.parse(body.occurredAt))) fail(400, 'VALIDATION_ERROR', 'Date requise')
  Object.assign(b, { shipmentStatus: 'PICKED_UP', shipmentVersion: (b.shipmentVersion ?? 0) + 1 })
  Object.assign(m, { status: 'COMPLETED', scannedParcelCount: 1, version: m.version + 1 })
  d.availability = 'AVAILABLE'
  notifyDispatcher(m, m.assignment, 'PICKUP_COMPLETED')
  audit(userId, 'MISSION_COMPLETE', 'MISSION', m.id)
  const result = { trackingEventId: crypto.randomUUID(), missionId: m.id, shipmentId: b.shipmentId, parcelId: b.parcelId,
    missionStatus: m.status, shipmentStatus: b.shipmentStatus, occurredAt: body.occurredAt, receivedAt: nowIso() }
  b.legStatus = 'STARTED'; b.legActualDeparture = result.occurredAt
  recordOperationalFact(m, b, me, 'SCAN_PICKUP', result, { condition: body.condition, proofIds: [body.recoveryProofId, body.damagePhotoId] })
  pickupConfirmations.set(scopedKey, { fingerprint, result })
  return result
}

function scanLoad(me, missionId, body, headers, userId) {
  const d = myDriver(me)
  const m = findOr404(db.missions, missionId, 'Mission')
  if (!linkedDelivery(m) || m.assignment?.driverId !== d.id) notFound('Livraison')
  if (m.assignment.status !== 'ACCEPTED' || (!['COMPLETED', 'FAILED'].includes(m.status) && (m.status !== 'IN_PROGRESS' || d.availability !== 'ON_MISSION' || d.currentVehicleId !== m.assignment.vehicleId)))
    fail(409, 'DELIVERY_NOT_IN_PROGRESS', 'Livraison non démarrée')
  const supplied = headers?.get?.('Idempotency-Key') ?? Object.entries(headers ?? {}).find(([k]) => k.toLowerCase() === 'idempotency-key')?.[1]
  if (!supplied) fail(400, 'VALIDATION_ERROR', 'Clé idempotence requise')
  const key = me.id + ':' + supplied
  const fingerprint = JSON.stringify([m.id, m.assignment.id, body.barcode, body.occurredAt])
  const prior = deliveryLoads.get(key)
  if (prior) {
    if (prior.fingerprint !== fingerprint) businessRule('IDEMPOTENCY_KEY_REUSED', 'Contenu différent')
    return prior.result
  }
  if (m.scannedParcelCount > 0) fail(409, 'DELIVERY_LOAD_ALREADY_RECORDED', 'Chargement déjà enregistré')
  if (m.status !== 'IN_PROGRESS') fail(409, 'DELIVERY_NOT_IN_PROGRESS', 'Livraison non active')
  const b = deliveryBooking(m, m.retryOfMissionId ? 'DELIVERY_FAILED' : 'PICKED_UP')
  if (body.barcode?.trim() !== b.trackingNumber + '-1') businessRule('PICKUP_BARCODE_MISMATCH', 'Code incorrect')
  if (!body.occurredAt || !Number.isFinite(Date.parse(body.occurredAt))) fail(400, 'VALIDATION_ERROR', 'Date requise')
  if (!m.retryOfMissionId) b.shipmentStatus = 'IN_TRANSIT'
  b.shipmentVersion = (b.shipmentVersion ?? 0) + 1
  m.scannedParcelCount = 1; m.deliveryLoadedAt = body.occurredAt; m.version++; m.updatedAt = nowIso()
  audit(userId, 'SCAN_LOAD', 'SHIPMENT', b.shipmentId)
  const result = { trackingEventId: crypto.randomUUID(), missionId: m.id, shipmentId: b.shipmentId, parcelId: b.parcelId,
    missionStatus: 'IN_PROGRESS', shipmentStatus: b.shipmentStatus, occurredAt: body.occurredAt, receivedAt: nowIso() }
  recordOperationalFact(m, b, me, 'SCAN_LOAD', result)
  deliveryLoads.set(key, { fingerprint, result })
  return result
}

function deliveryScope(me, missionId, completed = false) {
  const d = myDriver(me)
  const m = findOr404(db.missions, missionId, 'Mission')
  if (!linkedDelivery(m) || m.assignment?.driverId !== d.id) notFound('Livraison')
  if (m.assignment.status !== 'ACCEPTED' || (!(completed && ['COMPLETED', 'FAILED'].includes(m.status)) &&
    (m.status !== 'IN_PROGRESS' || d.availability !== 'ON_MISSION' || d.currentVehicleId !== m.assignment.vehicleId)))
    fail(409, 'DELIVERY_NOT_IN_PROGRESS', 'Livraison non active')
  return { d, m }
}

function deliveryCommand(me, missionId, body, headers, userId, completed) {
  const { d, m } = deliveryScope(me, missionId, true)
  const supplied = headers?.get?.('Idempotency-Key') ?? Object.entries(headers ?? {}).find(([k]) => k.toLowerCase() === 'idempotency-key')?.[1]
  if (!supplied || supplied.length > 100) fail(400, 'VALIDATION_ERROR', 'Cle idempotence requise')
  const type = completed ? 'DELIVERED' : 'OUT_FOR_DELIVERY'
  const key = me.id + ':' + type + ':' + supplied
  const fingerprint = JSON.stringify([m.id, m.assignment.id, body])
  const prior = deliveryCommands.get(key)
  if (prior) {
    if (prior.fingerprint !== fingerprint) businessRule('IDEMPOTENCY_KEY_REUSED', 'Contenu different')
    return prior.result
  }
  if (m.status !== 'IN_PROGRESS' || !m.scannedParcelCount || (completed ? !m.deliveryDepartedAt : m.deliveryDepartedAt))
    fail(409, 'DELIVERY_DEPARTURE_INVALID', 'Depart non autorise ou deja confirme')
  const b = deliveryBooking(m, completed ? 'OUT_FOR_DELIVERY' : m.retryOfMissionId ? 'DELIVERY_FAILED' : 'IN_TRANSIT')
  if (!completed && deliveriesFor(m).filter(x => x.deliveryDepartedAt).length >= (b.maxDeliveryAttempts ?? 3)) fail(409, 'DELIVERY_ATTEMPT_LIMIT', 'Plafond atteint')
  if (Number(b.codAmount ?? 0) !== 0) fail(409, 'DELIVERY_NOT_ELIGIBLE', 'Offre hors parcours direct')
  const time = Date.parse(body.occurredAt)
  const lower = Date.parse(completed ? m.deliveryDepartedAt : m.deliveryLoadedAt)
  if (!Number.isFinite(time) || time < lower || time > Date.now() + 300000) businessRule('DELIVERY_TIME_INVALID', 'Horodatage invalide')
  if (completed) {
    if (!body.recipientName?.trim() || !body.signatureId) businessRule('INVALID_DELIVERY_SIGNATURE', 'Nom et signature obligatoires')
    const proof = pickupProofs.get(body.signatureId)
    if (!proof || proof.kind !== 'DELIVERY_SIGNATURE' || proof.missionId !== m.id || proof.assignmentId !== m.assignment.id || proof.owner !== me.id) notFound('Signature')
    if (body.barcode?.trim() !== b.trackingNumber + '-1') businessRule('DELIVERY_BARCODE_MISMATCH', 'Code incorrect')
    if ((body.latitude == null) !== (body.longitude == null) || Math.abs(body.latitude ?? 0) > 90 || Math.abs(body.longitude ?? 0) > 180)
      businessRule('DELIVERY_LOCATION_INVALID', 'Coordonnees invalides')
    // Mock recipient addresses are not geocoded: an explicit justification is required.
    if (!body.locationJustification?.trim()) businessRule('DELIVERY_LOCATION_JUSTIFICATION_REQUIRED', 'Justification GPS obligatoire')
    m.status = 'COMPLETED'
    d.availability = 'AVAILABLE'
  } else m.deliveryDepartedAt = body.occurredAt
  b.shipmentStatus = type; b.shipmentVersion = (b.shipmentVersion ?? 0) + 1
  m.version++; m.updatedAt = nowIso()
  audit(userId, type, 'SHIPMENT', b.shipmentId)
  const result = { trackingEventId: crypto.randomUUID(), missionId: m.id, shipmentId: b.shipmentId, parcelId: b.parcelId,
    missionStatus: m.status, shipmentStatus: type, occurredAt: body.occurredAt, receivedAt: nowIso() }
  if (completed) {
    b.legStatus = 'COMPLETED'; b.legActualArrival = result.occurredAt
  }
  recordOperationalFact(m, b, me, type, result, { proofIds: completed ? [body.signatureId] : [] })
  deliveryNotices.set(result.trackingEventId, type)
  deliveryCommands.set(key, { fingerprint, result })
  return result
}

function failDeliveryCommand(me, missionId, body, headers, userId) {
  const { d, m } = deliveryScope(me, missionId, true)
  const supplied = headers?.get?.('Idempotency-Key') ?? Object.entries(headers ?? {}).find(([k]) => k.toLowerCase() === 'idempotency-key')?.[1]
  if (!supplied || supplied.length > 100) fail(400, 'VALIDATION_ERROR', 'Cle idempotence requise')
  const key = me.id + ':FAILED:' + supplied
  const fingerprint = JSON.stringify([m.id, m.assignment.id, body])
  const prior = deliveryCommands.get(key)
  if (prior) {
    if (prior.fingerprint !== fingerprint) businessRule('IDEMPOTENCY_KEY_REUSED', 'Contenu different')
    return prior.result
  }
  if (m.status !== 'IN_PROGRESS' || !m.deliveryDepartedAt) fail(409, 'DELIVERY_NOT_DEPARTED', 'Depart obligatoire')
  if (!['ABSENT', 'WRONG_ADDRESS', 'REFUSED', 'ACCESS_DENIED', 'DAMAGED', 'OTHER'].includes(body.reason)) fail(400, 'VALIDATION_ERROR', 'Motif invalide')
  if (['ABSENT', 'DAMAGED'].includes(body.reason) && !body.photoId) businessRule('DELIVERY_FAILURE_PHOTO_REQUIRED', 'Photo obligatoire')
  if (body.reason === 'OTHER' && !body.comment?.trim()) businessRule('DELIVERY_FAILURE_COMMENT_REQUIRED', 'Commentaire obligatoire')
  if (body.comment?.length > 500) fail(400, 'VALIDATION_ERROR', 'Commentaire trop long')
  if (body.photoId) {
    const proof = pickupProofs.get(body.photoId)
    if (!proof || proof.kind !== 'DELIVERY_FAILURE_PHOTO' || proof.missionId !== m.id || proof.assignmentId !== m.assignment.id || proof.owner !== me.id) notFound('Photo')
  }
  const time = Date.parse(body.occurredAt)
  if (!Number.isFinite(time) || time < Date.parse(m.deliveryDepartedAt) || time > Date.now() + 300000) businessRule('DELIVERY_TIME_INVALID', 'Horodatage invalide')
  const b = deliveryBooking(m, 'OUT_FOR_DELIVERY')
  m.status = 'FAILED'; m.failureReason = body.reason; m.version++; m.updatedAt = nowIso()
  deliveryFailureDetails.set(m.id, { failedAt: body.occurredAt, comment: body.comment?.trim() || null, photoId: body.photoId ?? null })
  b.shipmentStatus = 'DELIVERY_FAILED'; b.shipmentVersion = (b.shipmentVersion ?? 0) + 1
  d.availability = 'AVAILABLE'
  notifyDispatcher(m, m.assignment, 'DELIVERY_FAILED')
  audit(userId, 'DELIVERY_FAILED', 'SHIPMENT', b.shipmentId)
  const result = { trackingEventId: crypto.randomUUID(), missionId: m.id, shipmentId: b.shipmentId, parcelId: b.parcelId,
    missionStatus: 'FAILED', shipmentStatus: 'DELIVERY_FAILED', occurredAt: body.occurredAt, receivedAt: nowIso() }
  recordOperationalFact(m, b, me, 'FAILED', result, { reason: body.reason, comment: body.comment?.trim() || null, proofIds: [body.photoId] })
  deliveryCommands.set(key, { fingerprint, result })
  return result
}

/** Actions du chauffeur sur ses missions (spec 08). */
function driverAction(me, missionId, action, body, userId, headers) {
  const d = myDriver(me)
  const m = findOr404(db.missions, missionId, 'Mission')
  if (m.assignment?.driverId !== d.id) notFound('Mission')
  const a = m.assignment
  switch (action) {
    case 'accept':
      if (a.status === 'ACCEPTED') return m
      if (a.status !== 'PROPOSED') fail(409, 'ASSIGNMENT_ALREADY_ACCEPTED', 'Affectation déjà traitée')
      Object.assign(a, { status: 'ACCEPTED', respondedAt: nowIso() })
      Object.assign(m, { status: 'ASSIGNED', version: m.version + 1 })
      break
    case 'decline':
      if (!body.reason?.trim()) businessRule('REASON_REQUIRED', 'Le motif est obligatoire')
      if (a.status !== 'PROPOSED') fail(409, 'ASSIGNMENT_ALREADY_ACCEPTED', 'Affectation déjà traitée')
      if (linkedPickup(m) || linkedDelivery(m)) notifyDispatcher(m, a, linkedDelivery(m) ? 'DELIVERY_DECLINED' : 'PICKUP_DECLINED')
      m.history.push({ ...a, status: 'DECLINED', respondedAt: nowIso(), declineReason: body.reason })
      Object.assign(m, { assignment: null, status: 'PLANNED', version: m.version + 1 })
      break
    case 'start':
      if (a.status !== 'ACCEPTED') businessRule('ASSIGNMENT_NOT_ACCEPTED', 'Acceptez d’abord la mission')
      if (d.availability === 'OFF_DUTY') businessRule('DRIVER_OFF_DUTY', 'Démarrez votre service avant la mission')
      if ((linkedPickup(m) || linkedDelivery(m)) && d.currentVehicleId !== a.vehicleId) businessRule('DRIVER_WRONG_VEHICLE', 'Vehicule affecte requis')
      if (m.status === 'IN_PROGRESS') return m
      transition(m, ['ASSIGNED'], 'IN_PROGRESS')
      d.availability = 'ON_MISSION'
      break
    case 'complete':
      if (linkedDelivery(m)) fail(409, 'DELIVERY_CONFIRMATION_REQUIRED', 'Preuve de livraison requise')
      if (linkedPickup(m) && m.status !== 'COMPLETED') fail(409, 'PICKUP_CONFIRMATION_REQUIRED', 'Confirmation avec preuve requise')
      if (linkedPickup(m)) return m
      transition(m, ['IN_PROGRESS'], 'COMPLETED')
      d.availability = 'AVAILABLE'
      break
    case 'fail': {
      if (linkedDelivery(m)) fail(409, 'DELIVERY_FAILURE_COMMAND_REQUIRED', 'Echec livraison non disponible')
      if (linkedPickup(m)) {
        if (!['ABSENT', 'MISSING_PARCEL', 'WRONG_ADDRESS', 'REFUSED', 'ACCESS_DENIED', 'COD_UNAVAILABLE', 'DAMAGED', 'OTHER'].includes(body.reason))
          fail(400, 'VALIDATION_ERROR', 'Motif requis')
        if (a.status !== 'ACCEPTED' || !['IN_PROGRESS', 'FAILED'].includes(m.status))
          fail(409, 'PICKUP_NOT_IN_PROGRESS', 'Collecte non active')
        const supplied = headers?.get?.('Idempotency-Key') ?? Object.entries(headers ?? {}).find(([k]) => k.toLowerCase() === 'idempotency-key')?.[1]
        if (supplied != null && (!String(supplied).trim() || String(supplied).length > 100)) businessRule('IDEMPOTENCY_KEY_REQUIRED', 'Clé invalide')
        const key = me.id + ':' + (supplied == null ? 'legacy:' + m.id : 'client:' + supplied)
        const fingerprint = JSON.stringify([m.id, a.id, body.reason])
        const previous = pickupFailures.get(key)
        if (previous) {
          if (previous.fingerprint !== fingerprint) businessRule('IDEMPOTENCY_KEY_REUSED', 'Contenu différent')
          return previous.result
        }
        if (m.status !== 'IN_PROGRESS' || d.availability !== 'ON_MISSION') fail(409, 'PICKUP_NOT_IN_PROGRESS', 'Collecte non active')
        const booking = pickupBooking(m)
        transition(m, ['IN_PROGRESS'], 'FAILED')
        m.failureReason = body.reason
        d.availability = 'AVAILABLE'
        notifyDispatcher(m, a, 'PICKUP_FAILED')
        audit(userId, 'MISSION_FAILED', 'MISSION', m.id)
        const at = nowIso()
        recordOperationalFact(m, booking, me, 'FAILED', { trackingEventId: crypto.randomUUID(), occurredAt: at, receivedAt: at }, { reason: body.reason })
        pickupFailures.set(key, { fingerprint, result: clone(m) })
        return m
      }
      if (body.reason === 'MISSING_PARCEL') businessRule('PICKUP_FAILURE_REASON_INVALID', 'Motif réservé à la collecte')
      if (!body.reason) businessRule('REASON_REQUIRED', 'Le motif d’échec est obligatoire')
      transition(m, ['IN_PROGRESS'], 'FAILED')
      m.failureReason = body.reason
      d.availability = 'AVAILABLE'
      break
    }
    default:
      notFound()
  }
  audit(userId, `MISSION_${action.toUpperCase()}`, 'MISSION', m.id)
  return m
}

// ---------------------------------------------------------------------------- adaptateur axios
function match(pattern, path) {
  const keys = []
  const re = new RegExp('^' + pattern.replace(/:[a-zA-Z]+/g, (k) => (keys.push(k.slice(1)), '([^/]+)')) + '$')
  const m = path.match(re)
  return m ? Object.fromEntries(keys.map((k, i) => [k, decodeURIComponent(m[i + 1])])) : null
}

export async function mockAdapter(config) {
  await sleep(LATENCY_MS)
  const url = new URL(config.url, config.baseURL || 'http://mock')
  const method = (config.method ?? 'get').toLowerCase()
  const query = Object.fromEntries(
    Object.entries({ ...Object.fromEntries(url.searchParams), ...(config.params ?? {}) }).filter(([, v]) => v !== undefined && v !== ''),
  )
  const body = typeof config.data === 'string' ? JSON.parse(config.data || '{}') : (config.data ?? {})
  const respond = (status, data) => ({ data, status, statusText: String(status), headers: {}, config, request: {} })

  try {
    for (const [m, pattern, handler, opts = {}] of routes) {
      if (m !== method) continue
      const params = match(pattern, url.pathname)
      if (!params) continue
      const userId = opts.public ? null : currentUserId(config.headers)
      const me = params.tenantId ? membership(userId, params.tenantId, opts.roles ?? [], opts) : null
      const data = handler({ params, query, body, userId, me, headers: config.headers })
      return respond(opts.status ?? 200, data == null ? null : clone(data))
    }
    notFound(`Route simulée ${method.toUpperCase()} ${url.pathname}`)
  } catch (e) {
    if (!(e instanceof HttpProblem)) throw e
    const problem = { type: 'about:blank', title: e.code, status: e.status, detail: e.detail, instance: url.pathname, code: e.code, ...e.extra }
    const response = respond(e.status, problem)
    if (e.extra?.retryAfter) response.headers['retry-after'] = String(e.extra.retryAfter)
    throw new AxiosError(e.detail, String(e.status), config, {}, response)
  }
}
