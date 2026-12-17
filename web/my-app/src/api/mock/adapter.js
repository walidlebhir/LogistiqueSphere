import { AxiosError } from 'axios'
import { createDb, isoDate, PASSWORD, TENANT_ID, today } from './db'
import { b2bRoutes } from './b2bRoutes'
import { catalogRoutes } from './catalogRoutes'
import { bookingRoutes } from './bookingRoutes'

/**
 * Adaptateur axios qui simule le backend Spring (mêmes chemins, mêmes DTO, mêmes codes d'erreur
 * que logisphere/docs/openapi.yaml). Il reproduit les contrôles serveur utiles à l'interface :
 * authentification, appartenance et rôle (ADMIN toujours autorisé), 404 cross-tenant, verrou optimiste
 * (409 STALE_VERSION), quotas (403 QUOTA_EXCEEDED), validation (400 VALIDATION_ERROR) et règles métier (422).
 */
const db = createDb()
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
      tenantId: TENANT_ID, name: db.tenant.name, tenantStatus: db.tenant.status, role: e.role, membershipStatus: e.status,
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
  ['post', `${T}/missions/:missionId/assign`, ({ params, body, me, userId }) => assign(params.missionId, body, me, userId), { roles: ['DISPATCHER'] }],
  ['post', `${T}/missions/:missionId/cancel`, ({ params, body, userId }) => {
    const m = findOr404(db.missions, params.missionId, 'Mission')
    if (!body.reason?.trim()) businessRule('REASON_REQUIRED', 'Le motif d’annulation est obligatoire')
    transition(m, ['PLANNED', 'ASSIGNED'], 'CANCELLED')
    if (m.assignment) {
      m.history.push({ ...m.assignment, status: 'REVOKED' })
      m.assignment = null
    }
    m.cancelReason = body.reason
    audit(userId, 'MISSION_CANCELLED', 'MISSION', m.id, body.reason)
    return m
  }, { roles: ['DISPATCHER'] }],

  // ----- Missions du chauffeur ------------------------------------------------------------
  ['get', `${T}/my-missions`, ({ me, query }) => {
    const d = myDriver(me)
    const from = query.from || today()
    const to = query.to || from
    return db.missions.filter((m) => m.assignment?.driverId === d.id && m.scheduledDate >= from && m.scheduledDate <= to)
  }, { roles: ['DRIVER'], exact: true }],
  ['post', `${T}/my-missions/:missionId/:action`, ({ me, params, body, userId }) => driverAction(me, params.missionId, params.action, body, userId), { roles: ['DRIVER'], exact: true }],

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
function assign(missionId, body, me, userId) {
  requireFields(body, ['driverId'])
  const m = findOr404(db.missions, missionId, 'Mission')
  checkVersion(m, body.version)
  if (!['PLANNED', 'ASSIGNED'].includes(m.status)) businessRule('MISSION_NOT_MODIFIABLE', 'Mission démarrée ou terminée')
  const d = findOr404(db.drivers, body.driverId, 'Chauffeur')
  const vehicleId = body.vehicleId ?? d.currentVehicleId
  if (!vehicleId) businessRule('VEHICLE_REQUIRED', 'Choisissez un véhicule (le chauffeur n’a pas de véhicule habituel)')
  const v = vehicleView(findOr404(db.vehicles, vehicleId, 'Véhicule'))
  const usedByOther = db.missions.some((x) => x.id !== m.id && x.scheduledDate === m.scheduledDate && x.assignment?.vehicleId === v.id && x.assignment.driverId !== d.id && ['ASSIGNED', 'IN_PROGRESS'].includes(x.status))
  if (!v.documentsValid || ['MAINTENANCE', 'OUT_OF_SERVICE'].includes(v.status) || v.archivedAt) businessRule('VEHICLE_NOT_ASSIGNABLE', 'Véhicule en maintenance, hors service ou avec un document expiré à cette date')
  if (!d.licenseExpiry || d.licenseExpiry < m.scheduledDate) businessRule('LICENSE_EXPIRED', 'Permis du chauffeur expiré ou non renseigné à la date de la mission')
  if (!canDrive(d.licenseCategories, v.type)) businessRule('LICENSE_CATEGORY_MISMATCH', 'Catégorie de permis incompatible avec ce véhicule')
  const overlap = (x) =>
    x.id !== m.id && x.scheduledDate === m.scheduledDate && ['ASSIGNED', 'IN_PROGRESS'].includes(x.status) && x.assignment?.status === 'ACCEPTED' &&
    (x.assignment.driverId === d.id) && (!m.windowStart || !x.windowStart || (m.windowStart < x.windowEnd && x.windowStart < m.windowEnd))
  if (usedByOther || db.missions.some(overlap)) fail(409, 'ASSIGNMENT_CONFLICT', 'Le chauffeur ou le véhicule a déjà une affectation sur ce créneau')
  if (m.assignment) m.history.push({ ...m.assignment, status: 'REVOKED' })
  m.assignment = {
    id: crypto.randomUUID(), driverId: d.id, driverName: `${d.firstName} ${d.lastName}`, vehicleId: v.id, vehiclePlate: v.plateNumber,
    status: body.directAcceptance ? 'ACCEPTED' : 'PROPOSED', assignedByEmployeeId: me.id, assignedAt: nowIso(), respondedAt: body.directAcceptance ? nowIso() : null, declineReason: null,
  }
  // Mission ASSIGNED seulement quand l'affectation est acceptée (directement ou par le chauffeur).
  Object.assign(m, { status: body.directAcceptance ? 'ASSIGNED' : 'PLANNED', updatedAt: nowIso(), version: m.version + 1 })
  audit(userId, 'DRIVER_ASSIGNED', 'MISSION', m.id, `${d.firstName} ${d.lastName} / ${v.plateNumber}`)
  return m
}

/** Actions du chauffeur sur ses missions (spec 08). */
function driverAction(me, missionId, action, body, userId) {
  const d = myDriver(me)
  const m = findOr404(db.missions, missionId, 'Mission')
  if (m.assignment?.driverId !== d.id) businessRule('NOT_ASSIGNED_TO_DRIVER', 'Cette mission ne vous est pas affectée')
  const a = m.assignment
  switch (action) {
    case 'accept':
      if (a.status !== 'PROPOSED') fail(409, 'ASSIGNMENT_ALREADY_ACCEPTED', 'Affectation déjà traitée')
      Object.assign(a, { status: 'ACCEPTED', respondedAt: nowIso() })
      Object.assign(m, { status: 'ASSIGNED', version: m.version + 1 })
      break
    case 'decline':
      if (!body.reason?.trim()) businessRule('REASON_REQUIRED', 'Le motif est obligatoire')
      if (a.status !== 'PROPOSED') fail(409, 'ASSIGNMENT_ALREADY_ACCEPTED', 'Affectation déjà traitée')
      m.history.push({ ...a, status: 'DECLINED', respondedAt: nowIso(), declineReason: body.reason })
      Object.assign(m, { assignment: null, status: 'PLANNED', version: m.version + 1 })
      break
    case 'start':
      if (a.status !== 'ACCEPTED') businessRule('ASSIGNMENT_NOT_ACCEPTED', 'Acceptez d’abord la mission')
      if (d.availability === 'OFF_DUTY') businessRule('DRIVER_OFF_DUTY', 'Démarrez votre service avant la mission')
      transition(m, ['ASSIGNED'], 'IN_PROGRESS')
      d.availability = 'ON_MISSION'
      break
    case 'complete':
      transition(m, ['IN_PROGRESS'], 'COMPLETED')
      d.availability = 'AVAILABLE'
      break
    case 'fail':
      if (!body.reason) businessRule('REASON_REQUIRED', 'Le motif d’échec est obligatoire')
      transition(m, ['IN_PROGRESS'], 'FAILED')
      m.failureReason = body.reason
      d.availability = 'AVAILABLE'
      break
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
      const data = handler({ params, query, body, userId, me })
      return respond(opts.status ?? 200, data == null ? null : clone(data))
    }
    notFound(`Route simulée ${method.toUpperCase()} ${url.pathname}`)
  } catch (e) {
    if (!(e instanceof HttpProblem)) throw e
    const problem = { type: 'about:blank', title: e.code, status: e.status, detail: e.detail, instance: url.pathname, code: e.code, ...e.extra }
    throw new AxiosError(e.detail, String(e.status), config, {}, respond(e.status, problem))
  }
}
