import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Building2, Plus, Warehouse } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Badge } from '@/components/ui/Badge'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { FilterTabs } from '@/components/ui/Toolbar'
import { ConfirmModal } from '@/components/ui/ConfirmModal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatNumber } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useCloseSite, useSites } from './api'
import { SiteFormModal } from './SiteFormModal'

/**
 * Réseau du transporteur : agences et hubs (spec 02 admin, US-ADM-03).
 * Lecture : tout membre ; ouverture et fermeture : ADMIN. La fermeture est refusée
 * si des missions planifiées démarrent encore du site (règle serveur).
 */
export default function SitesPage() {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const writable = can('sites.write')
  const sites = useSites(tenantId)
  const [kind, setKind] = useState('')
  const [creating, setCreating] = useState(false)
  const [closing, setClosing] = useState(null)
  const close = useCloseSite(tenantId, () => setClosing(null))
  const list = (sites.data ?? []).filter((s) => !kind || s.kind === kind)

  return (
    <>
      <PageHeader
        title={t('sites.title')}
        subtitle={t('sites.subtitle')}
        actions={writable && <Button onClick={() => setCreating(true)}><Plus className="size-4" aria-hidden />{t('sites.add')}</Button>}
      />
      <Card>
        <FilterTabs
          className="mb-4"
          value={kind}
          onChange={setKind}
          options={[{ value: '', label: t('common.all') }, { value: 'AGENCY', label: t('status.siteKind.AGENCY') }, { value: 'HUB', label: t('status.siteKind.HUB') }]}
        />
        {sites.isPending ? (
          <TableSkeleton />
        ) : sites.isError ? (
          <ErrorState error={sites.error} onRetry={sites.refetch} />
        ) : list.length === 0 ? (
          <EmptyState message={t('sites.empty')} />
        ) : (
          <Table
            columns={[
              { label: t('sites.name') },
              { label: t('sites.address') },
              { label: t('sites.details') },
              { label: t('common.status') },
              ...(writable ? [{ label: t('common.actions'), end: true }] : []),
            ]}
          >
            {list.map((s) => {
              const Icon = s.kind === 'HUB' ? Warehouse : Building2
              return (
                <tr key={s.id}>
                  <td>
                    <div className="flex items-center gap-3">
                      <span className="grid size-9 place-items-center rounded-lg bg-brand-soft text-brand"><Icon className="size-4" aria-hidden /></span>
                      <div>
                        <p className="font-semibold">{s.name}</p>
                        <p className="ref text-xs">{s.code}</p>
                      </div>
                    </div>
                  </td>
                  <td className="text-slate-600">{s.address?.line1}<p className="text-xs">{s.address?.city}</p></td>
                  <td>
                    <Badge tone={s.kind === 'HUB' ? 'violet' : 'blue'} dot={false}>{t(`status.siteKind.${s.kind}`)}</Badge>
                    {s.relayPoint && <Badge tone="orange" dot={false} className="ms-1">{t('sites.relayPoint')}</Badge>}
                    {s.capacityM3 && <p className="mt-1 text-xs text-slate-500"><bdi>{formatNumber(s.capacityM3)} m³</bdi></p>}
                  </td>
                  <td><StatusBadge domain="site" value={s.status} /></td>
                  {writable && (
                    <td className="text-end">
                      {s.status === 'ACTIVE' && <Button size="sm" variant="outline" onClick={() => setClosing(s)}>{t('sites.close')}</Button>}
                    </td>
                  )}
                </tr>
              )
            })}
          </Table>
        )}
      </Card>
      {writable && (
        <>
          <SiteFormModal open={creating} tenantId={tenantId} onClose={() => setCreating(false)} />
          <ConfirmModal
            open={!!closing}
            title={t('sites.closeTitle', { name: closing?.name ?? '' })}
            message={t('sites.closeMessage')}
            confirmLabel={t('sites.close')}
            loading={close.isPending}
            error={close.error}
            onClose={() => setClosing(null)}
            onConfirm={() => closing && close.mutate(closing)}
          />
        </>
      )}
    </>
  )
}
