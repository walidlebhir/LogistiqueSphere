import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Check, CirclePlay, Flag, Power, TriangleAlert, X, XCircle } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { ReasonModal } from '@/components/ui/ReasonModal'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { formatDate, formatTime } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useToday } from '@/lib/useToday'
import { ReportIncidentModal } from '@/features/incidents/ReportIncidentModal'
import { FAIL_REASONS, useMissionAction, useMyDriver, useMyMissions, useShift } from './api'

/**
 * « Ma journée » du chauffeur (spec 08) : prise / fin de service, missions du jour
 * (accepter, refuser avec motif, démarrer, terminer, échec avec motif) et signalement d'incident.
 * Toutes les règles (permis expiré, service non démarré, mission non acceptée…) viennent du serveur.
 */
export default function MyDayPage() {
  const { t } = useTranslation()
  const { tenantId } = useTenant()
  const today = useToday()
  const me = useMyDriver(tenantId)
  const missions = useMyMissions(tenantId, { from: today, to: today })
  const shift = useShift(tenantId)
  const [prompt, setPrompt] = useState(null) // { mission, action: 'decline' | 'fail' }
  const act = useMissionAction(tenantId, () => setPrompt(null))
  const [reporting, setReporting] = useState(false)
  const d = me.data
  const onDuty = d && d.availability !== 'OFF_DUTY'

  return (
    <>
      <PageHeader
        title={t('myDay.title')}
        subtitle={formatDate(today, { dateStyle: 'full' })}
        actions={<Button variant="danger" onClick={() => setReporting(true)}><TriangleAlert className="size-4" aria-hidden />{t('incidents.report')}</Button>}
      />

      <Card className="mb-5">
        {me.isPending ? <Skeleton className="h-20" /> : me.isError ? <ErrorState error={me.error} onRetry={me.refetch} /> : (
          <div className="flex flex-wrap items-center gap-4">
            <div className="min-w-0 flex-1">
              <p className="text-lg font-bold">{d.fullName}</p>
              <p className="mt-1 flex flex-wrap items-center gap-2 text-[13px] text-slate-500">
                <StatusBadge domain="availability" value={d.availability} />
                <span>{t('myDay.vehicle')} : <span className="ref">{d.currentVehiclePlate ?? '—'}</span></span>
                <span dir="ltr" className="font-mono">{d.licenseCategories.join('/') || '—'}</span>
                {!d.licenseValid && <Badge tone="red">{t('myDay.licenseInvalid')}</Badge>}
              </p>
            </div>
            {onDuty ? (
              <Button variant="outline" loading={shift.isPending} onClick={() => shift.mutate({ action: 'end' })}><Power className="size-4" aria-hidden />{t('myDay.endShift')}</Button>
            ) : (
              <Button loading={shift.isPending} onClick={() => shift.mutate({ action: 'start' })}><CirclePlay className="size-4" aria-hidden />{t('myDay.startShift')}</Button>
            )}
          </div>
        )}
      </Card>

      <Card title={t('myDay.missions')}>
        {missions.isPending ? <Skeleton className="h-40" /> : missions.isError ? <ErrorState error={missions.error} onRetry={missions.refetch} /> : missions.data.length === 0 ? (
          <EmptyState message={t('myDay.noMission')} />
        ) : (
          <ul className="space-y-3">
            {missions.data.map((m) => {
              const a = m.assignment
              const busy = act.isPending && act.variables?.mission.id === m.id
              return (
                <li key={m.id} className="rounded-xl border border-line p-4">
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge domain="mission" value={m.type} />
                    <span className="min-w-0 flex-1 font-semibold">{m.label ?? '—'}</span>
                    <StatusBadge domain="missionStatus" value={m.status} />
                  </div>
                  <p className="mt-1.5 text-[13px] text-slate-500">
                    <span dir="ltr">{m.windowStart ? `${formatTime(m.windowStart)}–${formatTime(m.windowEnd)}` : '—'}</span>
                    {' · '}{t('missions.parcels', { count: m.parcelCount ?? 0 })}
                    {a?.vehiclePlate && <> · <span className="ref">{a.vehiclePlate}</span></>}
                  </p>
                  <div className="mt-3 flex flex-wrap gap-2">
                    {a?.status === 'PROPOSED' && (
                      <>
                        <Button size="sm" loading={busy} onClick={() => act.mutate({ mission: m, action: 'accept' })}><Check className="size-3.5" aria-hidden />{t('myDay.accept')}</Button>
                        <Button size="sm" variant="outline" onClick={() => setPrompt({ mission: m, action: 'decline' })}><X className="size-3.5" aria-hidden />{t('myDay.decline')}</Button>
                      </>
                    )}
                    {a?.status === 'ACCEPTED' && m.status === 'ASSIGNED' && (
                      <Button size="sm" loading={busy} onClick={() => act.mutate({ mission: m, action: 'start' })}><CirclePlay className="size-3.5" aria-hidden />{t('myDay.start')}</Button>
                    )}
                    {m.status === 'IN_PROGRESS' && (
                      <>
                        <Button size="sm" loading={busy} onClick={() => act.mutate({ mission: m, action: 'complete' })}><Flag className="size-3.5" aria-hidden />{t('myDay.complete')}</Button>
                        <Button size="sm" variant="outline" onClick={() => setPrompt({ mission: m, action: 'fail' })}><XCircle className="size-3.5" aria-hidden />{t('myDay.fail')}</Button>
                      </>
                    )}
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </Card>

      <ReasonModal
        open={!!prompt}
        title={prompt ? t(`myDay.${prompt.action}Title`) : ''}
        label={t('myDay.reason')}
        options={prompt?.action === 'fail' ? FAIL_REASONS : undefined}
        optionLabel={(r) => t(`failReason.${r}`)}
        confirmLabel={prompt ? t(`myDay.${prompt.action}`) : ''}
        loading={act.isPending}
        error={act.error}
        onClose={() => setPrompt(null)}
        onConfirm={(reason) => prompt && act.mutate({ ...prompt, reason })}
      />
      <ReportIncidentModal
        open={reporting}
        onClose={() => setReporting(false)}
        tenantId={tenantId}
        missions={missions.data ?? []}
        defaults={{ vehicleId: d?.currentVehicleId ?? '' }}
      />
    </>
  )
}
