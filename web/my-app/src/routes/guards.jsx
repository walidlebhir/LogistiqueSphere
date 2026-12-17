import { useEffect, useState } from 'react'
import { Navigate, Outlet, useLocation, useParams } from 'react-router'
import { useTranslation } from 'react-i18next'
import { ShieldX } from 'lucide-react'
import { useAuthStore } from '@/stores/authStore'
import { useSession } from '@/features/auth/useSession'
import { can } from '@/lib/permissions'
import { Logo } from '@/components/ui/Logo'

/**
 * RequireAuth : session valide, sinon redirection vers /login (avec retour prévu).
 * Au rechargement, l'accessToken (en mémoire) est perdu : on restaure via le refreshToken.
 */
export function RequireAuth() {
  const location = useLocation()
  const { accessToken, refreshToken, user } = useAuthStore()
  const { restore } = useSession()
  const [restoring, setRestoring] = useState(!user && !!refreshToken)

  useEffect(() => {
    if (!user && refreshToken) restore().finally(() => setRestoring(false))
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  if (restoring) return <FullPageLoader />
  if (!accessToken && !refreshToken) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  if (!user) return <FullPageLoader />
  return <Outlet />
}

/**
 * RequireTenant : l'utilisateur doit être membre ACTIF du tenant de l'URL ;
 * sinon (invitation non acceptée, autre tenant) il est renvoyé vers le choix d'espace.
 */
export function RequireTenant() {
  const { tenantId } = useParams()
  const membership = useAuthStore((s) => s.memberships.find((m) => m.tenantId === tenantId))
  if (!membership || membership.membershipStatus !== 'ACTIVE') return <Navigate to="/espaces" replace />
  return <Outlet />
}

/**
 * RequirePermission : vérifie une permission de la matrice (lib/permissions) pour le rôle courant.
 * Confort d'interface uniquement : le serveur reste seul juge (RG-TR-13).
 */
export function RequirePermission({ permission, children }) {
  const { tenantId } = useParams()
  const role = useAuthStore((s) => s.memberships.find((m) => m.tenantId === tenantId)?.role)
  if (!can(role, permission)) return <Forbidden />
  return children
}

export function Forbidden() {
  const { t } = useTranslation()
  return (
    <div className="card mx-auto mt-10 flex max-w-lg flex-col items-center gap-3 py-12 text-center">
      <span className="grid size-12 place-items-center rounded-full bg-red-50 text-red-600"><ShieldX className="size-6" aria-hidden /></span>
      <p className="font-bold">{t('errors.FORBIDDEN')}</p>
      <p className="text-sm text-slate-500">{t('common.forbiddenHint')}</p>
    </div>
  )
}

function FullPageLoader() {
  return (
    <div className="grid min-h-screen place-items-center bg-navy">
      <Logo className="animate-pulse" />
    </div>
  )
}

/** Accueil d'un espace : le chauffeur arrive sur « Ma journée », les autres sur le tableau de bord. */
export function TenantHome() {
  const { tenantId } = useParams()
  const role = useAuthStore((s) => s.memberships.find((m) => m.tenantId === tenantId)?.role)
  return <Navigate to={role === 'DRIVER' ? 'my-day' : 'dashboard'} replace />
}
