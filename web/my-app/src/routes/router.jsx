/* oxlint-disable react/only-export-components -- fichier de configuration des routes */
import { lazy, Suspense } from 'react'
import { createBrowserRouter, Navigate } from 'react-router'
import { BusinessLayout } from '@/components/layout/BusinessLayout'
import { Skeleton } from '@/components/ui/States'
import { NAVIGATION } from '@/components/layout/navigation'
import { RequireAuth, RequirePermission, RequireTenant, TenantHome } from './guards'
import { ProLayout, RequireBusinessCustomer, RequireOwner } from '@/features/b2b/ProLayout'
import { PublicLayout } from '@/features/catalog/PublicLayout'

// Chargement à la demande : chaque écran est un fichier JS séparé dans le build.
const LandingPage = lazy(() => import('@/features/landing/LandingPage'))
const LoginPage = lazy(() => import('@/features/auth/LoginPage'))
const RegisterCarrierPage = lazy(() => import('@/features/auth/RegisterCarrierPage'))
const ActivatePage = lazy(() => import('@/features/auth/ActivatePage'))
const TenantsPage = lazy(() => import('@/features/auth/TenantsPage'))
const AccountPage = lazy(() => import('@/features/auth/AccountPage'))
const DashboardPage = lazy(() => import('@/features/dashboard/DashboardPage'))
const MyDayPage = lazy(() => import('@/features/driver/MyDayPage'))
const PickupPlanningPage = lazy(() => import('@/features/dispatch/PickupPlanningPage'))
const OperationalTrackingPage = lazy(() => import('@/features/dispatch/OperationalTrackingPage'))
const MissionsPage = lazy(() => import('@/features/missions/MissionsPage'))
const DispatchPage = lazy(() => import('@/features/dispatch/DispatchPage'))
const IncidentsPage = lazy(() => import('@/features/incidents/IncidentsPage'))
const VehiclesPage = lazy(() => import('@/features/fleet/VehiclesPage'))
const DriversPage = lazy(() => import('@/features/drivers/DriversPage'))
const SitesPage = lazy(() => import('@/features/sites/SitesPage'))
const MarketplacePage = lazy(() => import('@/features/marketplace/MarketplacePage'))
const TeamPage = lazy(() => import('@/features/team/TeamPage'))
const SubscriptionPage = lazy(() => import('@/features/subscription/SubscriptionPage'))
const AuditPage = lazy(() => import('@/features/audit/AuditPage'))
const SettingsPage = lazy(() => import('@/features/settings/SettingsPage'))
const OffersPage = lazy(() => import('@/features/offers/OffersPage'))
const BookingRequestsPage = lazy(() => import('@/features/bookings/BookingRequestsPage'))
const ComingSoonPage = lazy(() => import('@/features/common/ComingSoonPage'))
// Espace client professionnel (B2B, spec 03) : inscription séparée et écrans propres sous /pro.
const RegisterBusinessPage = lazy(() => import('@/features/b2b/RegisterBusinessPage'))
const ProDashboardPage = lazy(() => import('@/features/b2b/ProDashboardPage'))
const ShipmentsPage = lazy(() => import('@/features/b2b/ShipmentsPage'))
const CustomerTrackingPage = lazy(() => import('@/features/tracking/CustomerTrackingPage'))
const PublicTrackingPage = lazy(() => import('@/features/tracking/PublicTrackingPage'))
const GuestTrackingPage = lazy(() => import('@/features/tracking/GuestTrackingPage'))
const RecipientsPage = lazy(() => import('@/features/b2b/RecipientsPage'))
const CodPage = lazy(() => import('@/features/b2b/CodPage'))
const ProTeamPage = lazy(() => import('@/features/b2b/ProTeamPage'))
const ApiKeysPage = lazy(() => import('@/features/b2b/ApiKeysPage'))
const OrganizationPage = lazy(() => import('@/features/b2b/OrganizationPage'))
// Marketplace publique des entreprises de livraison (specs 01, 02, 03) : sans compte, et dans l'espace pro.
const CatalogPage = lazy(() => import('@/features/catalog/CatalogPage'))
const CarrierPublicPage = lazy(() => import('@/features/catalog/CarrierPublicPage'))

const page = (el) => <Suspense fallback={<Skeleton className="h-96 w-full rounded-2xl" />}>{el}</Suspense>
/** Écran protégé par une permission de la matrice (lib/permissions) : sinon page « accès refusé ». */
const guarded = (permission, el) => page(<RequirePermission permission={permission}>{el}</RequirePermission>)

/** Modules du menu dont l'API n'existe pas encore côté backend (« en cours de développement »). */
const SOON = NAVIGATION.flatMap((s) => s.items).filter((i) => i.soon).map((i) => i.path)

export const router = createBrowserRouter([
  { path: '/', element: page(<LandingPage />) },
  { path: '/login', element: page(<LoginPage />) },
  { path: '/inscription', element: page(<RegisterCarrierPage />) },
  { path: '/activation', element: page(<ActivatePage />) },
  { path: '/pro/inscription', element: page(<RegisterBusinessPage />) },
  {
    // Marketplace publique : consultation libre ; « Choisir » demande la connexion (US-VIS-04).
    element: <PublicLayout />,
    children: [
      { path: '/marketplace', element: page(<CatalogPage />) },
      { path: '/marketplace/tracking', element: page(<PublicTrackingPage />) },
      { path: '/marketplace/guest-tracking', element: page(<GuestTrackingPage />) },
      { path: '/marketplace/:carrierId', element: page(<CarrierPublicPage />) },
    ],
  },
  {
    // Espace Business : authentification puis contexte tenant explicite dans l'URL (RG-TR-02).
    element: <RequireAuth />,
    children: [
      { path: '/espaces', element: page(<TenantsPage />) },
      { element: <PublicLayout />, children: [
        { path: '/marketplace/my-shipments', element: page(<CustomerTrackingPage />) },
        { path: '/marketplace/my-shipments/:bookingId', element: page(<CustomerTrackingPage />) },
      ] },
      {
        // Espace client professionnel : membre actif d'une organisation cliente (contrôle serveur à chaque appel).
        path: '/pro',
        element: <RequireBusinessCustomer />,
        children: [
          {
            element: <ProLayout />,
            children: [
              { index: true, element: <Navigate to="dashboard" replace /> },
              { path: 'dashboard', element: page(<ProDashboardPage />) },
              { path: 'shipments', element: page(<ShipmentsPage />) },
              { path: 'shipments/:bookingId', element: page(<CustomerTrackingPage pro />) },
              { path: 'carriers', element: page(<CatalogPage basePath="/pro/carriers" embedded />) },
              { path: 'carriers/:carrierId', element: page(<CarrierPublicPage basePath="/pro/carriers" embedded />) },
              { path: 'recipients', element: page(<RecipientsPage />) },
              { path: 'cod', element: page(<CodPage />) },
              { path: 'team', element: page(<ProTeamPage />) },
              { path: 'api-keys', element: page(<RequireOwner><ApiKeysPage /></RequireOwner>) },
              { path: 'organization', element: page(<OrganizationPage />) },
            ],
          },
        ],
      },
      {
        path: '/t/:tenantId',
        element: <RequireTenant />,
        children: [
          {
            element: <BusinessLayout />,
            children: [
              { index: true, element: <TenantHome /> },
              { path: 'dashboard', element: page(<DashboardPage />) },
              { path: 'my-day', element: guarded('driver.self', <MyDayPage />) },
              { path: 'pickup-planning', element: guarded('pickupPlanning.read', <PickupPlanningPage />) },
              { path: 'tracking', element: guarded('tracking.read', <OperationalTrackingPage />) },
              { path: 'tracking/:shipmentId', element: guarded('tracking.read', <OperationalTrackingPage />) },
              { path: 'missions', element: guarded('missions.read', <MissionsPage />) },
              { path: 'dispatch', element: guarded('missions.read', <DispatchPage />) },
              { path: 'incidents', element: guarded('incidents.read', <IncidentsPage />) },
              { path: 'fleet', element: guarded('fleet.read', <VehiclesPage />) },
              { path: 'drivers', element: guarded('drivers.read', <DriversPage />) },
              { path: 'sites', element: guarded('sites.read', <SitesPage />) },
              { path: 'marketplace', element: guarded('profile.read', <MarketplacePage />) },
              { path: 'offers', element: guarded('offers.manage', <OffersPage />) },
              { path: 'booking-requests', element: guarded('bookings.manage', <BookingRequestsPage />) },
              { path: 'team', element: guarded('team.manage', <TeamPage />) },
              { path: 'subscription', element: guarded('subscription.read', <SubscriptionPage />) },
              { path: 'audit', element: guarded('audit.read', <AuditPage />) },
              { path: 'settings', element: guarded('settings.write', <SettingsPage />) },
              { path: 'account', element: page(<AccountPage />) },
              ...SOON.map((p) => ({ path: p, element: page(<ComingSoonPage titleKey={`nav.${p}`} />) })),
            ],
          },
        ],
      },
    ],
  },
  { path: '*', element: <Navigate to="/" replace /> },
])
