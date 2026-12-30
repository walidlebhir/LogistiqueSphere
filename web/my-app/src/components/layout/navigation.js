import {
  House, CalendarDays, Shuffle, TriangleAlert, Truck, IdCard, Building2, Store, ShieldCheck,
  Layers, ScrollText, Settings, Sun, Tag, Users, Wallet, Code, Map, Inbox,
} from 'lucide-react'

/**
 * Menu de l'espace Business (Pilotage / Opérations / Entreprise), filtré par la matrice des droits.
 * `permission` : clé de lib/permissions ; `soon` : écran dont l'API n'existe pas encore côté backend.
 */
export const NAVIGATION = [
  {
    section: 'nav.pilotage',
    items: [
      { path: 'dashboard', label: 'nav.dashboard', icon: House, hideFor: ['DRIVER'] },
      { path: 'my-day', label: 'nav.myDay', icon: Sun, permission: 'driver.self' },
      { path: 'offers', label: 'nav.offers', icon: Tag, permission: 'offers.manage' },
      { path: 'booking-requests', label: 'nav.bookingRequests', icon: Inbox, permission: 'bookings.manage' },
      { path: 'clients', label: 'nav.clients', icon: Users, soon: true, roles: ['ADMIN', 'SALES', 'AGENT'] },
    ],
  },
  {
    section: 'nav.operations',
    items: [
      { path: 'pickup-planning', label: 'nav.pickupPlanning', icon: Inbox, permission: 'pickupPlanning.read' },
      { path: 'missions', label: 'nav.missions', icon: CalendarDays, permission: 'missions.read' },
      { path: 'dispatch', label: 'nav.dispatch', icon: Shuffle, permission: 'missions.read' },
      { path: 'tracking', label: 'nav.tracking', icon: Map, permission: 'tracking.read' },
      { path: 'incidents', label: 'nav.incidents', icon: TriangleAlert, permission: 'incidents.read', badge: 'openIncidents' },
      { path: 'fleet', label: 'nav.fleet', icon: Truck, permission: 'fleet.read' },
      { path: 'drivers', label: 'nav.drivers', icon: IdCard, permission: 'drivers.read' },
    ],
  },
  {
    section: 'nav.management',
    items: [
      { path: 'sites', label: 'nav.sites', icon: Building2, permission: 'sites.read', hideFor: ['DRIVER'] },
      { path: 'marketplace', label: 'nav.marketplace', icon: Store, permission: 'profile.read', hideFor: ['DRIVER'] },
      { path: 'team', label: 'nav.team', icon: ShieldCheck, permission: 'team.manage' },
      { path: 'subscription', label: 'nav.subscription', icon: Layers, permission: 'subscription.read' },
      { path: 'finance', label: 'nav.finance', icon: Wallet, soon: true, roles: ['ADMIN', 'ACCOUNTANT'] },
      { path: 'audit', label: 'nav.audit', icon: ScrollText, permission: 'audit.read' },
      { path: 'integrations', label: 'nav.integrations', icon: Code, soon: true, roles: ['ADMIN'] },
      { path: 'settings', label: 'nav.settings', icon: Settings, permission: 'settings.write' },
    ],
  },
]
