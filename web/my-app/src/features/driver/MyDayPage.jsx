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
import { PickupExecutionPanel } from './PickupExecutionPanel'
import { DeliveryLoadPanel } from './DeliveryLoadPanel'
import { FAIL_REASONS, PICKUP_FAIL_REASONS, useMissionAction, useMissionNotifications, useMyDriver, useMyMissions, usePickupContact, useShift } from './api'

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
  const [missionDate, setMissionDate] = useState(today)
  const missions = useMyMissions(tenantId, { from: missionDate, to: missionDate })
  const notifications = useMissionNotifications(tenantId)
  const shift = useShift(tenantId)
  const [prompt, setPrompt] = useState(null) // { mission, action: 'decline' | 'fail' }
  const pickupFailurePrompt = prompt?.action === 'fail' && prompt.mission.type === 'PICKUP' && prompt.mission.parcelCount > 0 && !!prompt.mission.transportLegId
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

      <Card className="mb-5" title={t('myDay.notifications')}>
        {notifications.isPending ? <Skeleton className="h-10" /> : notifications.isError
          ? <ErrorState error={notifications.error} onRetry={notifications.refetch} />
          : notifications.data.length === 0 ? <EmptyState message={t('myDay.noNotification')} />
            : <ul className="max-h-48 space-y-2 overflow-auto">
                {notifications.data.map((notice) => (
                  <li key={notice.id} className="rounded-lg border border-line px-3 py-2 text-sm">
                    <p className="font-medium">{t(`myDay.notice.${notice.templateCode}`)}</p>
                    <p className="text-xs text-slate-500">{formatDate(notice.createdAt)} · {formatTime(notice.createdAt)}</p>
                  </li>
                ))}
              </ul>}
      </Card>

      <Card title={t('myDay.missions')}>
        <label className="mb-3 flex flex-wrap items-center gap-2 text-sm">
          {t('myDay.missionDate')}
          <input type="date" className="input max-w-48" value={missionDate} onChange={(e) => setMissionDate(e.target.value || today)} />
        </label>
        {missions.isPending ? <Skeleton className="h-40" /> : missions.isError ? <ErrorState error={missions.error} onRetry={missions.refetch} /> : missions.data.length === 0 ? (
          <EmptyState message={t('myDay.noMission')} />
        ) : (
          <ul className="space-y-3">
            {missions.data.map((m) => {
              const a = m.assignment
              const linked = m.type === 'PICKUP' && m.parcelCount > 0 && !!m.transportLegId
              const delivery = m.type === 'DELIVERY' && m.parcelCount > 0 && !!m.transportLegId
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
                  {m.status === 'FAILED' && m.failureReason && <p className="mt-2 text-sm text-red-700">{t(linked && m.failureReason === 'ABSENT' ? 'failReason.PICKUP_ABSENT' : `failReason.${m.failureReason}`, { defaultValue: m.failureReason })}</p>}
                  {linked && m.status === 'IN_PROGRESS' && <><PickupContact tenantId={tenantId} missionId={m.id} /><PickupExecutionPanel key={m.id} tenantId={tenantId} mission={m} /></>}
                  {delivery && m.status === 'IN_PROGRESS' && <DeliveryLoadPanel key={m.id} tenantId={tenantId} mission={m} />}
                  {delivery && m.status === 'COMPLETED' && m.deliveryDepartedAt && <p className="mt-2 text-sm font-semibold text-green-700">{t('directDelivery.delivered')}</p>}
                  <div className="mt-3 flex flex-wrap gap-2">
                    {a?.status === 'PROPOSED' && (
                      <>
                        <Button size="sm" loading={busy} onClick={() => act.mutate({ mission: m, action: 'accept' })}><Check className="size-3.5" aria-hidden />{t('myDay.accept')}</Button>
                        <Button size="sm" variant="outline" onClick={() => setPrompt({ mission: m, action: 'decline' })}><X className="size-3.5" aria-hidden />{t('myDay.decline')}</Button>
                      </>
                    )}
                    {a?.status === 'ACCEPTED' && m.status === 'ASSIGNED' && (
                      (linked || delivery) && d?.currentVehicleId !== a.vehicleId
                        ? <Button size="sm" loading={shift.isPending} disabled={d?.availability === 'ON_MISSION'} onClick={() => shift.mutate({ action: 'start', vehicleId: a.vehicleId })}>{t('myDay.useAssignedVehicle')}</Button>
                        : <Button size="sm" loading={busy} disabled={!onDuty} onClick={() => act.mutate({ mission: m, action: 'start' })}><CirclePlay className="size-3.5" aria-hidden />{t('myDay.start')}</Button>
                    )}
                    {m.status === 'IN_PROGRESS' && (
                      <>
                        {!linked && !delivery && <Button size="sm" loading={busy} onClick={() => act.mutate({ mission: m, action: 'complete' })}><Flag className="size-3.5" aria-hidden />{t('myDay.complete')}</Button>}
                        {!delivery && <Button size="sm" variant="outline" onClick={() => setPrompt({ mission: m, action: 'fail' })}><XCircle className="size-3.5" aria-hidden />{t('myDay.fail')}</Button>}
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
        options={prompt?.action === 'fail' ? (pickupFailurePrompt ? PICKUP_FAIL_REASONS : FAIL_REASONS) : undefined}
        optionLabel={(r) => t(pickupFailurePrompt && r === 'ABSENT' ? 'failReason.PICKUP_ABSENT' : `failReason.${r}`)}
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


function PickupContact({ tenantId, missionId }) {
  const { t } = useTranslation()
  const contact = usePickupContact(tenantId, missionId)
  if (contact.isPending) return <Skeleton className="mt-3 h-12" />
  if (contact.isError) return <ErrorState error={contact.error} onRetry={contact.refetch} />
  const a = contact.data
  return <div className="mt-3 rounded-lg bg-slate-50 p-3 text-sm">
    <p className="font-semibold">{t('myDay.pickupContact')}</p>
    <p>{[a.contactName, a.contactPhone].filter(Boolean).join(' · ')}</p>
    <p>{[a.line1, a.line2, a.postalCode, a.city, a.countryCode].filter(Boolean).join(', ')}</p>
  </div>
}
