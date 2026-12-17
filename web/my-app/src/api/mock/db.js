/**
 * Données de démonstration du mode simulé (VITE_USE_MOCK=true).
 * Les objets ont EXACTEMENT la forme des DTO du backend (VehicleView, DriverView, SiteView…)
 * et reprennent les comptes du profil dev (R__dev_seed_transporteur.sql) : mot de passe motdepasse42.
 * Les dates sont relatives à aujourd'hui pour rendre visibles les alertes J-30 / J-7.
 */
import { createB2bSeed } from './b2bSeed'

const DAY = 86_400_000
export const today = () => new Date().toLocaleDateString('sv-SE')
export const isoDate = (offsetDays) => new Date(Date.now() + offsetDays * DAY).toLocaleDateString('sv-SE')
const at = (hh, mm = 0) => {
  const d = new Date()
  d.setHours(hh, mm, 0, 0)
  return d.toISOString()
}
const now = () => new Date().toISOString()

export const TENANT_ID = '5f0c7a8e-1b2d-4c3e-9f10-a1b2c3d4e5f6'
export const PASSWORD = 'motdepasse42'

// Identifiants lisibles pour la démo (forme UUID respectée)
const id = (prefix, n) => `${prefix}000000-0000-4000-8000-${String(n).padStart(12, '0')}`

export function createDb() {
  const users = [
    { id: id('a1', 1), email: 'admin@atlas.test', firstName: 'Amine', lastName: 'Benjelloun', phone: '+212 600 00 00 01', locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 2), email: 'dispatch@atlas.test', firstName: 'Nadia', lastName: 'El Amrani', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 3), email: 'flotte@atlas.test', firstName: 'Rachid', lastName: 'Moussaoui', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 4), email: 'agent@atlas.test', firstName: 'Salma', lastName: 'Chraibi', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 5), email: 'compta@atlas.test', firstName: 'Leila', lastName: 'Kettani', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 6), email: 'commercial@atlas.test', firstName: 'Omar', lastName: 'Tazi', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 11), email: 'chauffeur1@atlas.test', firstName: 'Youssef', lastName: 'Amrani', phone: '+212 661 23 45 67', locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 12), email: 'chauffeur2@atlas.test', firstName: 'Karim', lastName: 'Mansouri', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 13), email: 'chauffeur3@atlas.test', firstName: 'Nabil', lastName: 'Bennani', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 14), email: 'chauffeur4@atlas.test', firstName: 'Sara', lastName: 'El Idrissi', phone: null, locale: 'fr', status: 'ACTIVE' },
    { id: id('a1', 15), email: 'chauffeur5@atlas.test', firstName: 'Hamza', lastName: 'Berrada', phone: null, locale: 'fr', status: 'ACTIVE' },
  ]

  const tenant = {
    id: TENANT_ID, name: 'Atlas Express', status: 'ACTIVE', odooRef: 'ODOO-TEN-0042', rejectionReason: null,
    submittedAt: '2026-11-02T09:00:00Z', activatedAt: '2026-11-05T10:00:00Z',
    defaultCurrency: 'MAD', timezone: 'Africa/Casablanca', defaultLocale: 'fr', autoAcceptBookings: false,
  }

  const addr = (line1, city) => ({ line1, line2: null, city, region: null, postalCode: null, countryCode: 'MA', latitude: null, longitude: null })
  const agencies = [
    { id: id('b1', 1), kind: 'AGENCY', name: 'Agence Casablanca Maarif', code: 'CASA-01', address: addr('45 bd Zerktouni', 'Casablanca'), relayPoint: true, capacityM3: null, status: 'ACTIVE' },
    { id: id('b1', 2), kind: 'AGENCY', name: 'Agence Rabat Agdal', code: 'RBT-01', address: addr('12 av. Fal Ould Oumeir', 'Rabat'), relayPoint: false, capacityM3: null, status: 'ACTIVE' },
  ]
  const hubs = [
    { id: id('b2', 1), kind: 'HUB', name: 'Hub Casablanca Settat', code: 'HUB-CASA', address: addr('Zone industrielle Ouled Saleh', 'Bouskoura'), relayPoint: false, capacityM3: 1800, status: 'ACTIVE' },
  ]
  const CASA = agencies[0].id

  const employees = [
    ['ADMIN', null, 0], ['DISPATCHER', CASA, 1], ['FLEET_MANAGER', null, 2], ['AGENT', CASA, 3], ['ACCOUNTANT', null, 4], ['SALES', null, 5],
    ['DRIVER', CASA, 6], ['DRIVER', CASA, 7], ['DRIVER', CASA, 8], ['DRIVER', CASA, 9], ['DRIVER', CASA, 10],
  ].map(([role, agencyId, i], n) => ({
    id: id('c1', n + 1), userId: users[i].id, email: users[i].email, firstName: users[i].firstName, lastName: users[i].lastName,
    role, agencyId, status: 'ACTIVE', invitedAt: '2026-11-05T10:00:00Z', joinedAt: '2026-11-06T08:00:00Z',
  }))
  // Un chauffeur invité sans dossier : permet de tester la création de dossier chauffeur.
  employees.push({ id: id('c1', 20), userId: null, email: 'nouveau.chauffeur@atlas.test', firstName: null, lastName: null, role: 'DRIVER', agencyId: CASA, status: 'INVITED', invitedAt: now(), joinedAt: null })
  employees.push({ id: id('c1', 21), userId: id('a1', 16), email: 'imane@atlas.test', firstName: 'Imane', lastName: 'Alaoui', role: 'DRIVER', agencyId: CASA, status: 'ACTIVE', invitedAt: now(), joinedAt: now() })

  const vehicle = (n, plateNumber, label, type, maxWeightKg, maxVolumeM3, agencyId, equipment, ins, insp, status, version = 1) => ({
    id: id('d1', n), plateNumber, label, type, maxWeightKg, maxVolumeM3, agencyId, equipment,
    insuranceExpiry: isoDate(ins), inspectionExpiry: isoDate(insp), status, archivedAt: null,
    createdAt: '2026-11-06T08:00:00Z', updatedAt: now(), version,
  })
  const vehicles = [
    vehicle(1, '12345-A-6', 'Renault Master', 'VAN', 1400, 12, CASA, ['TAIL_LIFT'], 7, 140, 'IN_USE', 3),
    vehicle(2, '23871-B-6', 'Iveco Daily', 'VAN', 3000, 16, CASA, ['TAIL_LIFT'], 210, 95, 'AVAILABLE'),
    vehicle(3, '45012-A-6', 'Renault Kangoo frigo', 'VAN', 650, 3.5, CASA, ['REFRIGERATED'], 25, 300, 'AVAILABLE', 2),
    vehicle(4, '7781-H-6', 'Yamaha 125', 'MOTORBIKE', 30, 0.15, CASA, [], 180, 180, 'AVAILABLE'),
    vehicle(5, '90311-D-1', 'Isuzu NPR 7,5 t', 'TRUCK', 4500, 30, hubs[0].id, ['TAIL_LIFT'], 320, -3, 'OUT_OF_SERVICE', 4),
    vehicle(6, '66120-A-1', 'Volvo FH 460', 'SEMI_TRAILER', 24000, 82, hubs[0].id, [], 90, 60, 'MAINTENANCE', 2),
    vehicle(7, '33410-B-6', 'Peugeot Partner', 'VAN', 800, 3.3, CASA, [], 150, 200, 'IN_USE'),
  ]

  const driver = (n, empIndex, licenseNumber, licenseCategories, expiry, skills, vehicleIndex, availability) => {
    const e = employees[empIndex]
    return {
      id: id('e1', n), employeeId: e.id, userId: e.userId, firstName: e.firstName, lastName: e.lastName, email: e.email,
      employeeStatus: e.status, agencyId: e.agencyId, licenseNumber, licenseCategories, licenseExpiry: isoDate(expiry),
      currentVehicleId: vehicleIndex == null ? null : vehicles[vehicleIndex].id, availability, skills, version: 1,
    }
  }
  const drivers = [
    driver(1, 6, 'C-998812', ['B', 'C'], 400, ['FRAGILE'], 0, 'ON_MISSION'),
    driver(2, 7, 'C-118273', ['B', 'C'], 520, ['FRAGILE'], 1, 'AVAILABLE'),
    driver(3, 8, 'B-551920', ['B'], 260, ['REFRIGERATED'], 2, 'AVAILABLE'),
    driver(4, 9, 'B-667120', ['B'], 28, ['ADR'], 6, 'ON_MISSION'),
    driver(5, 10, 'C-450012', ['B', 'C'], 330, ['FRAGILE', 'ADR'], null, 'OFF_DUTY'),
  ]

  const mission = (n, type, label, start, end, status, parcelCount, assignment = null, history = []) => ({
    id: id('f1', n), type, status, label, agencyId: CASA, scheduledDate: today(), windowStart: at(...start), windowEnd: at(...end),
    routeOrder: n, transportLegId: null, failureReason: null, cancelReason: null, parcelCount, assignment, history,
    createdAt: now(), updatedAt: now(), version: 1,
  })
  const assignment = (d, v, status) => ({
    id: crypto.randomUUID(), driverId: d.id, driverName: `${d.firstName} ${d.lastName}`, vehicleId: v.id, vehiclePlate: v.plateNumber,
    status, assignedByEmployeeId: employees[1].id, assignedAt: at(7, 30), respondedAt: status === 'ACCEPTED' ? at(7, 45) : null, declineReason: null,
  })
  const missions = [
    mission(1, 'PICKUP', 'Aïn Sebaâ → Hub Casa', [9], [12], 'PLANNED', 3),
    mission(2, 'DELIVERY', 'Hub Casa → Maarif', [10], [14], 'PLANNED', 2),
    mission(3, 'PICKUP', 'Bouskoura → Hub Casa', [11], [13], 'PLANNED', 1),
    mission(4, 'TRANSFER', 'Hub Casa → Hub Tanger', [14], [16], 'PLANNED', 12),
    mission(5, 'RETURN', 'Hay Hassani → Agence Maarif', [15], [18], 'PLANNED', 1),
    mission(6, 'DELIVERY', 'Hub Casa → Anfa (13 arrêts)', [8], [13], 'IN_PROGRESS', 13, assignment(drivers[0], vehicles[0], 'ACCEPTED')),
    mission(7, 'DELIVERY', 'Hub Casa → Sidi Maârouf', [13], [17], 'ASSIGNED', 11, assignment(drivers[3], vehicles[6], 'ACCEPTED')),
    mission(8, 'PICKUP', 'Zone Lissasfa → Hub Casa', [8], [10, 30], 'COMPLETED', 5, assignment(drivers[1], vehicles[1], 'ACCEPTED')),
    mission(9, 'DELIVERY', 'Hub Casa → Bourgogne', [14], [18], 'PLANNED', 6, assignment(drivers[0], vehicles[0], 'PROPOSED')),
  ]

  const incident = (n, type, description, extra = {}) => ({
    id: id('g1', n), type, status: 'OPEN', description, vehicleId: null, missionId: null, shipmentId: null, evidenceUrls: [],
    reportedByEmployeeId: employees[6].id, createdAt: new Date(Date.now() - n * 25 * 60_000).toISOString(),
    escalatedAt: null, resolvedAt: null, resolutionNote: null, ...extra,
  })
  const incidents = [
    incident(1, 'ABSENT', 'Destinataire absent (2e passage) — Hay Hassani', { missionId: missions[5].id }),
    incident(2, 'DAMAGE', 'Colis endommagé constaté au chargement', { missionId: missions[6].id, reportedByEmployeeId: employees[3].id }),
    incident(3, 'BREAKDOWN', 'Panne moteur sur la rocade, véhicule immobilisé', { vehicleId: vehicles[4].id, reportedByEmployeeId: employees[9].id }),
  ]

  const profile = {
    id: id('h1', 1), tenantId: TENANT_ID, legalName: 'Atlas Express SARL', displayName: 'Atlas Express',
    description: 'Messagerie express B2B et B2C sur l’axe Casablanca – Rabat – Marrakech.', logoUrl: null,
    publicEmail: 'contact@atlas.test', publicPhone: '+212 522 00 00 00',
    openingHours: [{ day: 'MONDAY', opens: '08:00', closes: '19:00' }, { day: 'SATURDAY', opens: '09:00', closes: '13:00' }],
    terms: 'Conditions générales de transport Atlas Express.', ratingAvg: 4.7, ratingCount: 312, marketplaceStatus: 'PUBLISHED',
  }

  const zones = [
    { id: id('i1', 1), name: 'Grand Casablanca', countryCode: 'MA', region: 'Casablanca-Settat', city: 'Casablanca', postalCodes: ['20000', '20250'], excluded: false },
    { id: id('i1', 2), name: 'Rabat-Salé', countryCode: 'MA', region: 'Rabat-Salé-Kénitra', city: 'Rabat', postalCodes: [], excluded: false },
  ]

  const quotas = { USERS: 20, VEHICLES: 50, SHIPMENTS: 5000, API_CALLS: 100000 }
  const usageCounters = { SHIPMENTS: 1284, API_CALLS: 18450 }

  const audit = [
    { id: crypto.randomUUID(), actorUserId: users[0].id, action: 'EMPLOYEE_INVITED', entityType: 'EMPLOYEE', entityId: employees[3].id, details: 'agent@atlas.test (AGENT)', occurredAt: '2026-11-06T08:00:00Z' },
    { id: crypto.randomUUID(), actorUserId: users[2].id, action: 'VEHICLE_REGISTERED', entityType: 'VEHICLE', entityId: vehicles[1].id, details: '23871-B-6', occurredAt: '2026-11-07T09:30:00Z' },
  ]

  // Espace client professionnel : comptes et données d'une organisation cliente de démonstration.
  const pro = createB2bSeed()
  users.push(...pro.users)

  return { b2b: pro.b2b, users, tenant, agencies, hubs, employees, vehicles, drivers, missions, incidents, profile, zones, quotas, usageCounters, audit }
}
