import { Outlet } from 'react-router'
import { useTranslation } from 'react-i18next'
import { TriangleAlert } from 'lucide-react'
import { Sidebar } from './Sidebar'
import { Topbar } from './Topbar'
import { env } from '@/config/env'
import { useTenant } from '@/lib/useTenant'

/** Gabarit de l'espace transporteur : barre latérale + barre supérieure + bandeaux d'état + contenu. */
export function BusinessLayout() {
  const { t } = useTranslation()
  const { membership } = useTenant()
  const status = membership?.tenantStatus
  return (
    <div className="flex min-h-screen">
      <Sidebar />
      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar />
        {env.useMock && <p className="border-b border-orange-200/60 bg-gradient-to-r from-orange-50 via-brand-soft to-orange-50 px-7 py-1.5 text-center text-xs font-medium text-orange-800">{t('common.mockBanner')}</p>}
        {/* RG-ADM-01 / 02 : tenant suspendu, fermé ou dossier non validé → bandeau d'alerte */}
        {status && status !== 'ACTIVE' && (
          <p role="status" className="flex items-center justify-center gap-2 border-b border-red-200/70 bg-red-50 px-7 py-2 text-center text-[13px] font-medium text-red-700">
            <TriangleAlert className="size-4" aria-hidden />
            {t(`tenantBanner.${status}`, { defaultValue: t('tenantBanner.OTHER', { status }) })}
          </p>
        )}
        <main className="mx-auto w-full max-w-[1400px] flex-1 animate-fade-up px-4 py-7 sm:px-8 sm:py-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
