import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Archive, CircleCheck, FileText, Pencil, Plus, Truck, Wrench, Ban, RotateCcw } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { KpiCard } from '@/components/ui/KpiCard'
import { Table } from '@/components/ui/Table'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { Badge } from '@/components/ui/Badge'
import { ReasonModal } from '@/components/ui/ReasonModal'
import { FilterTabs, SearchInput } from '@/components/ui/Toolbar'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { daysUntil, formatNumber } from '@/lib/format'
import { useDebounce } from '@/lib/useDebounce'
import { useTenant } from '@/lib/useTenant'
import { useSites, siteNames } from '@/features/sites/api'
import { DocumentAlerts } from '@/features/dashboard/widgets'
import { useDocumentAlerts, useVehicleTransition, useVehicles } from './api'
import { VehicleFormModal } from './VehicleFormModal'

const STATUSES = ['AVAILABLE', 'IN_USE', 'MAINTENANCE', 'OUT_OF_SERVICE']

/** Transitions autorisées par statut (mêmes règles que VehicleService). */
const ACTIONS = {
  AVAILABLE: ['maintenance', 'out-of-service', 'archive'],
  IN_USE: ['out-of-service'],
  MAINTENANCE: ['return-to-service', 'out-of-service', 'archive'],
  OUT_OF_SERVICE: ['return-to-service', 'maintenance', 'archive'],
}
const ACTION_ICON = { maintenance: Wrench, 'out-of-service': Ban, 'return-to-service': RotateCcw, archive: Archive }

/** Échéance d'un document : expiré (rouge), J-30 (orange), à jour (vert), non renseigné (gris). */
function DocChip({ label, date }) {
  const { t } = useTranslation()
  if (!date) return <Badge tone="gray" dot={false}>{label} · {t('fleet.missing')}</Badge>
  const days = daysUntil(date)
  const tone = days < 0 ? 'red' : days <= 30 ? 'orange' : 'green'
  const text = days < 0 ? t('fleet.expired') : days <= 30 ? t('fleet.inDays', { days }) : t('fleet.ok')
  return <Badge tone={tone} dot={false}>{label} · {text}</Badge>
}

/**
 * Gestion de la flotte (spec 09 responsable flotte, maquette 03).
 * Lecture : FLEET_MANAGER, DISPATCHER ; création, modification et changements de statut : FLEET_MANAGER (+ ADMIN).
 */
export default function VehiclesPage() {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const writable = can('fleet.write')
  const [status, setStatus] = useState('')
  const [search, setSearch] = useState('')
  const [archived, setArchived] = useState(false)
  const q = useDebounce(search)
  const vehicles = useVehicles(tenantId, { status: status || undefined, search: q || undefined, includeArchived: archived || undefined })
  const allVehicles = useVehicles(tenantId)
  const alerts = useDocumentAlerts(tenantId)
  const sites = useSites(tenantId)
  const names = useMemo(() => siteNames(sites.data), [sites.data])
  const [editing, setEditing] = useState(null) // null = fermé, {} = création, véhicule = modification
  const [pending, setPending] = useState(null) // { vehicle, action } en attente de motif
  const transition = useVehicleTransition(tenantId, () => setPending(null))

  const stats = useMemo(() => {
    const list = allVehicles.data?.content ?? []
    return {
      total: list.length,
      available: list.filter((v) => v.status === 'AVAILABLE').length,
      maintenance: list.filter((v) => v.status === 'MAINTENANCE').length,
      docs: list.filter((v) => !v.documentsValid).length,
    }
  }, [allVehicles.data])

  // La mise hors service et l'archivage demandent un motif (obligatoire pour la mise hors service).
  const run = (vehicle, action) => (['out-of-service', 'archive', 'maintenance'].includes(action) ? setPending({ vehicle, action }) : transition.mutate({ vehicle, action }))

  return (
    <>
      <PageHeader
        title={t('fleet.title')}
        subtitle={t('fleet.subtitle')}
        actions={writable && <Button onClick={() => setEditing({})}><Plus className="size-4" aria-hidden />{t('fleet.add')}</Button>}
      />

      <div className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <KpiCard compact label={t('fleet.kpiTotal')} value={stats.total} icon={Truck} tone="blue" />
        <KpiCard compact label={t('fleet.kpiAvailable')} value={stats.available} icon={CircleCheck} tone="green" />
        <KpiCard compact label={t('fleet.kpiMaintenance')} value={stats.maintenance} icon={Wrench} tone="amber" />
        <KpiCard compact label={t('fleet.kpiDocs')} value={stats.docs} icon={FileText} tone="red" />
      </div>

      <Card className="mb-5">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <FilterTabs options={[{ value: '', label: t('common.all') }, ...STATUSES.map((s) => ({ value: s, label: t(`status.vehicle.${s}`) }))]} value={status} onChange={setStatus} />
          <div className="flex flex-wrap items-center gap-3">
            <label className="flex items-center gap-2 text-[13px] text-slate-600">
              <input type="checkbox" className="size-4 accent-brand" checked={archived} onChange={(e) => setArchived(e.target.checked)} />
              {t('fleet.showArchived')}
            </label>
            <SearchInput value={search} onChange={setSearch} placeholder={t('fleet.searchPlaceholder')} className="w-full sm:w-64" />
          </div>
        </div>

        {vehicles.isPending ? (
          <TableSkeleton />
        ) : vehicles.isError ? (
          <ErrorState error={vehicles.error} onRetry={vehicles.refetch} />
        ) : vehicles.data.content.length === 0 ? (
          <EmptyState message={t('fleet.empty')} action={writable && <Button size="sm" onClick={() => setEditing({})}>{t('fleet.add')}</Button>} />
        ) : (
          <Table
            minWidth={1000}
            columns={[
              { label: t('fleet.colPlate') },
              { label: t('fleet.colType') },
              { label: t('fleet.colCapacity') },
              { label: t('fleet.colSite') },
              { label: t('fleet.colDocs') },
              { label: t('fleet.colStatus') },
              ...(writable ? [{ label: t('common.actions'), end: true }] : []),
            ]}
          >
            {vehicles.data.content.map((v) => (
              <tr key={v.id} className={v.archivedAt ? 'opacity-60' : undefined}>
                <td>
                  <p className="ref" dir="ltr">{v.plateNumber}</p>
                  <p className="text-xs text-slate-500">{v.label ?? '—'}</p>
                </td>
                <td>
                  {t(`status.vehicleType.${v.type}`)}
                  {v.equipment?.length > 0 && <p className="text-xs text-slate-500">{v.equipment.map((e) => t(`fleet.equip.${e}`, { defaultValue: e })).join(' · ')}</p>}
                </td>
                <td className="whitespace-nowrap"><bdi>{formatNumber(v.maxWeightKg)} kg · {formatNumber(v.maxVolumeM3)} m³</bdi></td>
                <td className="max-w-48 truncate">{names[v.agencyId] ?? '—'}</td>
                <td>
                  <div className="flex flex-col items-start gap-1">
                    <DocChip label={t('fleet.insurance')} date={v.insuranceExpiry} />
                    <DocChip label={t('fleet.inspection')} date={v.inspectionExpiry} />
                  </div>
                </td>
                <td>{v.archivedAt ? <Badge tone="gray">{t('fleet.archived')}</Badge> : <StatusBadge domain="vehicle" value={v.status} />}</td>
                {writable && (
                  <td className="text-end">
                    {!v.archivedAt && (
                      <div className="inline-flex gap-1">
                        <Button size="sm" variant="outline" onClick={() => setEditing(v)} aria-label={t('common.edit')} title={t('common.edit')}>
                          <Pencil className="size-3.5" aria-hidden />
                        </Button>
                        {(ACTIONS[v.status] ?? []).map((a) => {
                          const Icon = ACTION_ICON[a]
                          return (
                            <Button key={a} size="sm" variant="ghost" title={t(`fleet.action.${a}`)} aria-label={t(`fleet.action.${a}`)}
                              disabled={transition.isPending} onClick={() => run(v, a)}>
                              <Icon className="size-4" aria-hidden />
                            </Button>
                          )
                        })}
                      </div>
                    )}
                  </td>
                )}
              </tr>
            ))}
          </Table>
        )}
      </Card>

      <DocumentAlerts title={t('fleet.alertsTitle')} alerts={alerts.data} isPending={alerts.isPending} error={alerts.error} onRetry={alerts.refetch} tenantId={tenantId} />

      {writable && (
        <>
          <VehicleFormModal open={editing !== null} vehicle={editing?.id ? editing : null} sites={sites.data ?? []} tenantId={tenantId} onClose={() => setEditing(null)} />
          <ReasonModal
            open={!!pending}
            title={pending ? t(`fleet.action.${pending.action}`) + ` · ${pending.vehicle.plateNumber}` : ''}
            label={t('fleet.reason')}
            required={pending?.action === 'out-of-service'}
            confirmLabel={pending ? t(`fleet.action.${pending.action}`) : ''}
            tone={pending?.action === 'maintenance' ? 'primary' : 'danger'}
            loading={transition.isPending}
            error={transition.error}
            onClose={() => setPending(null)}
            onConfirm={(reason) => pending && transition.mutate({ ...pending, reason })}
          />
        </>
      )}
    </>
  )
}
