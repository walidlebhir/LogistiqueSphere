import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Car, Pencil, Plus } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { Avatar } from '@/components/ui/Avatar'
import { Badge } from '@/components/ui/Badge'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { FilterTabs, SearchInput } from '@/components/ui/Toolbar'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { daysUntil, formatDate } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useVehicles } from '@/features/fleet/api'
import { useEmployees } from '@/features/team/api'
import { DocumentAlerts } from '@/features/dashboard/widgets'
import { useDrivers, useLicenseAlerts } from './api'
import { DriverFormModal } from './DriverFormModal'
import { UsualVehicleModal } from './UsualVehicleModal'

const AVAILABILITIES = ['AVAILABLE', 'ON_MISSION', 'OFF_DUTY']

/**
 * Chauffeurs (spec 09) : dossiers (permis, catégories, compétences), véhicule habituel, alertes de permis.
 * Lecture : FLEET_MANAGER, DISPATCHER ; écriture : FLEET_MANAGER (+ ADMIN).
 */
export default function DriversPage() {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const writable = can('drivers.write')
  const [availability, setAvailability] = useState('')
  const [search, setSearch] = useState('')
  const drivers = useDrivers(tenantId, { availability: availability || undefined })
  const alerts = useLicenseAlerts(tenantId)
  const vehicles = useVehicles(tenantId, {}, { enabled: writable })
  // La liste des employés est réservée à l'ADMIN : sinon on saisit l'identifiant de l'employé.
  const employees = useEmployees(tenantId, { enabled: writable && can('team.manage') })
  const allDrivers = useDrivers(tenantId, {}, { enabled: writable && can('team.manage') })
  const [editing, setEditing] = useState(null)
  const [vehicleFor, setVehicleFor] = useState(null)

  const candidates = useMemo(() => {
    if (!employees.data || !allDrivers.data) return null
    const taken = new Set(allDrivers.data.map((d) => d.employeeId))
    return employees.data.filter((e) => e.role === 'DRIVER' && e.status !== 'DISABLED' && !taken.has(e.id))
  }, [employees.data, allDrivers.data])

  const list = useMemo(() => {
    const q = search.trim().toLowerCase()
    return (drivers.data ?? []).filter((d) => !q || `${d.fullName} ${d.email} ${d.licenseNumber ?? ''}`.toLowerCase().includes(q))
  }, [drivers.data, search])

  return (
    <>
      <PageHeader
        title={t('drivers.title')}
        subtitle={t('drivers.subtitle')}
        actions={writable && <Button onClick={() => setEditing({})}><Plus className="size-4" aria-hidden />{t('drivers.add')}</Button>}
      />

      <Card className="mb-5">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <FilterTabs options={[{ value: '', label: t('common.all') }, ...AVAILABILITIES.map((a) => ({ value: a, label: t(`status.availability.${a}`) }))]} value={availability} onChange={setAvailability} />
          <SearchInput value={search} onChange={setSearch} placeholder={t('drivers.searchPlaceholder')} className="w-full sm:w-72" />
        </div>
        {drivers.isPending ? (
          <TableSkeleton />
        ) : drivers.isError ? (
          <ErrorState error={drivers.error} onRetry={drivers.refetch} />
        ) : list.length === 0 ? (
          <EmptyState message={t('drivers.empty')} action={writable && <Button size="sm" onClick={() => setEditing({})}>{t('drivers.add')}</Button>} />
        ) : (
          <Table
            minWidth={920}
            columns={[
              { label: t('drivers.colDriver') },
              { label: t('drivers.colLicense') },
              { label: t('drivers.colSkills') },
              { label: t('drivers.colVehicle') },
              { label: t('drivers.colAvailability') },
              ...(writable ? [{ label: t('common.actions'), end: true }] : []),
            ]}
          >
            {list.map((d) => {
              const days = d.licenseExpiry ? daysUntil(d.licenseExpiry) : null
              return (
                <tr key={d.id}>
                  <td>
                    <div className="flex items-center gap-3">
                      <Avatar name={d.fullName} />
                      <div>
                        <p className="font-semibold">{d.fullName}</p>
                        <p className="text-xs text-slate-500" dir="ltr">{d.email}</p>
                      </div>
                    </div>
                  </td>
                  <td>
                    <p className="font-mono text-[13px]" dir="ltr">{d.licenseNumber ?? '—'} · {d.licenseCategories.join('/') || '—'}</p>
                    {days == null ? (
                      <Badge tone="gray" className="mt-1">{t('drivers.noLicense')}</Badge>
                    ) : days <= 30 ? (
                      <Badge tone={days < 0 ? 'red' : 'orange'} className="mt-1">{days < 0 ? t('fleet.expired') : t('drivers.expiresIn', { days })}</Badge>
                    ) : (
                      <p className="text-xs text-slate-500">{formatDate(d.licenseExpiry)}</p>
                    )}
                  </td>
                  <td className="text-xs text-slate-600">{d.skills?.length ? d.skills.map((s) => t(`drivers.skill.${s}`, { defaultValue: s })).join(' · ') : '—'}</td>
                  <td><span className="ref">{d.currentVehiclePlate ?? '—'}</span></td>
                  <td>
                    <StatusBadge domain="availability" value={d.availability} />
                    {d.employeeStatus !== 'ACTIVE' && <StatusBadge domain="employee" value={d.employeeStatus} className="ms-1" />}
                  </td>
                  {writable && (
                    <td className="text-end">
                      <div className="inline-flex gap-1">
                        <Button size="sm" variant="outline" onClick={() => setEditing(d)}><Pencil className="size-3.5" aria-hidden />{t('common.edit')}</Button>
                        <Button size="sm" variant="ghost" onClick={() => setVehicleFor(d)} title={t('drivers.usualVehicle')} aria-label={t('drivers.usualVehicle')}>
                          <Car className="size-4" aria-hidden />
                        </Button>
                      </div>
                    </td>
                  )}
                </tr>
              )
            })}
          </Table>
        )}
      </Card>

      <DocumentAlerts title={t('drivers.alertsTitle')} alerts={alerts.data} isPending={alerts.isPending} error={alerts.error} onRetry={alerts.refetch} tenantId={tenantId} />

      {writable && (
        <>
          <DriverFormModal open={editing !== null} driver={editing?.id ? editing : null} candidates={candidates} tenantId={tenantId} onClose={() => setEditing(null)} />
          <UsualVehicleModal driver={vehicleFor} vehicles={vehicles.data?.content ?? []} tenantId={tenantId} onClose={() => setVehicleFor(null)} />
        </>
      )}
    </>
  )
}
