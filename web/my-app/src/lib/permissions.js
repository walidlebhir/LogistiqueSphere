/**
 * Matrice des droits côté interface, recopiée des contrôles du backend
 * (TenantService.requireMembership + TenantRoles : ADMIN a toujours accès, sauf mention « exact »).
 *
 * Masquer un bouton n'est qu'un confort : le serveur reste seul juge (RG-TR-13) et
 * l'interface gère toujours un 403 éventuel.
 */
export const ROLES = ['ADMIN', 'SALES', 'DISPATCHER', 'AGENT', 'ACCOUNTANT', 'FLEET_MANAGER', 'DRIVER']

const P = {
  // Opérations (DispatchService : READERS = DISPATCHER, FLEET_MANAGER ; PLANNERS = DISPATCHER)
  'overview.read': ['DISPATCHER', 'FLEET_MANAGER'],
  'pickupPlanning.read': ['DISPATCHER'],
  'tracking.read': ['DISPATCHER'],
  'missions.read': ['DISPATCHER', 'FLEET_MANAGER'],
  'missions.write': ['DISPATCHER'],
  // Flotte et chauffeurs (READERS = FLEET_MANAGER, DISPATCHER ; WRITERS = FLEET_MANAGER)
  'fleet.read': ['FLEET_MANAGER', 'DISPATCHER'],
  'fleet.write': ['FLEET_MANAGER'],
  'drivers.read': ['FLEET_MANAGER', 'DISPATCHER'],
  'drivers.write': ['FLEET_MANAGER'],
  // Incidents (IncidentService)
  'incidents.read': ROLES,
  'incidents.report': ['DISPATCHER', 'AGENT', 'FLEET_MANAGER', 'DRIVER'],
  'incidents.escalate': ['DISPATCHER'],
  'incidents.resolve': ['DISPATCHER', 'FLEET_MANAGER'],
  // Réseau et profil (CarrierService)
  'sites.read': ROLES,
  'sites.write': [],
  'zones.read': ROLES,
  'zones.write': [],
  'profile.read': ROLES,
  'profile.write': ['SALES'],
  'profile.publish': [],
  // Offres, grilles tarifaires et file des réservations (OfferService, RateCardService, BookingService : MANAGERS = SALES)
  'offers.manage': ['SALES'],
  'bookings.manage': ['SALES'],
  // Gestion (TenantService, SubscriptionService, AuditService)
  'team.manage': [],
  'subscription.read': ['ACCOUNTANT'],
  'audit.read': [],
  'settings.write': [],
}

/** Actions réservées à un rôle précis, même pour un ADMIN (le backend exige une fiche chauffeur). */
const EXACT = { 'driver.self': ['DRIVER'] }

/**
 * @param {string|undefined} role rôle de l'utilisateur sur le tenant courant
 * @param {string} permission clé de la matrice
 */
export function can(role, permission) {
  if (!role) return false
  if (EXACT[permission]) return EXACT[permission].includes(role)
  if (!(permission in P)) throw new Error(`Permission inconnue : ${permission}`)
  return role === 'ADMIN' || P[permission].includes(role)
}
