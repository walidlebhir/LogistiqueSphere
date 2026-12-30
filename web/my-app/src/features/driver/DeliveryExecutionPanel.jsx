import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Camera, CheckCircle2, MapPin, Truck } from 'lucide-react'
import { myMissionsApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { Button } from '@/components/ui/Button'
import { errorMessage } from '@/lib/errorMessage'
import { DeliveryFailureForm } from './DeliveryFailureForm'
import { CameraScan, SignaturePad } from './PickupExecutionPanel'

export function DeliveryExecutionPanel({ tenantId, mission }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const [failureMode, setFailureMode] = useState(false)
  const intent = useRef(null)
  const refresh = () => Promise.all([all.myMissions(tenantId), all.missions(tenantId), all.overview(tenantId),
    keys.driverMe(tenantId), ['tenant', tenantId, 'delivery-failures'], ['tenant', tenantId, 'dispatch-notifications'], ['b2b', 'shipment-status']].map(queryKey => qc.invalidateQueries({ queryKey })))
  const depart = useMutation({
    mutationFn: () => {
      intent.current ??= { key: crypto.randomUUID(), body: { occurredAt: new Date().toISOString() } }
      return myMissionsApi.departDelivery(tenantId, mission.id, intent.current.body, intent.current.key)
    },
    onSuccess: refresh,
  })
  const departed = Boolean(mission.deliveryDepartedAt) || depart.isSuccess
  return <section className="mt-3 space-y-3 rounded-xl border border-line p-3">
    <p className="flex items-center gap-2 text-sm font-semibold text-green-700">
      <CheckCircle2 className="size-4" aria-hidden />{t(departed ? 'directDelivery.departed' : mission.retryOfMissionId ? 'deliveryFailure.retryLoaded' : 'directDelivery.loaded')}
    </p>
    {!departed ? <>
      <Button type="button" size="sm" onClick={() => depart.mutate()} loading={depart.isPending} disabled={depart.isPending}>
        <Truck className="size-4" aria-hidden />{t('directDelivery.confirmDeparture')}
      </Button>
      {depart.isError && <p role="alert" className="text-sm text-red-700">{errorMessage(depart.error)}</p>}
    </> : <>
      <div className="flex flex-wrap gap-2">
        <Button type="button" size="sm" variant={failureMode ? 'outline' : 'primary'} onClick={() => setFailureMode(false)}>{t('directDelivery.proof')}</Button>
        <Button type="button" size="sm" variant={failureMode ? 'primary' : 'outline'} onClick={() => setFailureMode(true)}>{t('deliveryFailure.declare')}</Button>
      </div>
      {failureMode ? <DeliveryFailureForm tenantId={tenantId} mission={mission} refresh={refresh} /> : <DeliveryProof tenantId={tenantId} mission={mission} refresh={refresh} />}
    </>}
  </section>
}

function DeliveryProof({ tenantId, mission, refresh }) {
  const { t } = useTranslation()
  const [barcode, setBarcode] = useState('')
  const [recipientName, setRecipientName] = useState('')
  const [signature, setSignature] = useState(null)
  const [camera, setCamera] = useState(false)
  const [locating, setLocating] = useState(false)
  const [location, setLocation] = useState(null)
  const [locationMessage, setLocationMessage] = useState('')
  const [justification, setJustification] = useState('')
  const intent = useRef(null)
  const uploaded = useRef(null)
  const confirmation = useMutation({
    mutationFn: async () => {
      if (!uploaded.current) uploaded.current = (await myMissionsApi.uploadDeliverySignature(tenantId, mission.id, signature)).id
      intent.current ??= { key: crypto.randomUUID(), body: {
        barcode: barcode.trim(), recipientName: recipientName.trim(), signatureId: uploaded.current,
        occurredAt: new Date().toISOString(), latitude: location?.latitude ?? null, longitude: location?.longitude ?? null,
        locationJustification: justification.trim() || null,
      } }
      return myMissionsApi.confirmDelivery(tenantId, mission.id, intent.current.body, intent.current.key)
    },
    onSuccess: refresh,
  })
  const change = (setter, value) => { setter(value); intent.current = null; confirmation.reset() }
  const captureLocation = () => {
    if (!navigator.geolocation) {
      change(setLocation, null); setLocationMessage(t('directDelivery.gpsUnavailable')); return
    }
    setLocating(true)
    navigator.geolocation.getCurrentPosition(position => {
      change(setLocation, { latitude: position.coords.latitude, longitude: position.coords.longitude })
      setLocationMessage(t('directDelivery.gpsRecorded')); setLocating(false)
    }, () => {
      change(setLocation, null); setLocationMessage(t('directDelivery.gpsUnavailable')); setLocating(false)
    }, { enableHighAccuracy: true, timeout: 12000, maximumAge: 0 })
  }
  const busy = confirmation.isPending
  const valid = barcode.trim() && recipientName.trim() && signature && (location || justification.trim())
  if (confirmation.isSuccess) return <p role="status" className="flex gap-2 rounded-lg bg-green-50 p-3 text-sm font-semibold text-green-700"><CheckCircle2 className="size-4" aria-hidden />{t('directDelivery.delivered')}</p>
  return <form className="space-y-3" onSubmit={e => { e.preventDefault(); if (valid && !busy && !locating) confirmation.mutate() }}>
    <h3 className="text-sm font-semibold">{t('directDelivery.proof')}</h3>
    <label className="block text-sm">{t('pickupExecution.barcode')}
      <input className="input mt-1 w-full" dir="ltr" maxLength={40} required disabled={busy} value={barcode} onChange={e => change(setBarcode, e.target.value)} />
    </label>
    <Button type="button" size="sm" variant="outline" disabled={busy} onClick={() => setCamera(v => !v)}><Camera className="size-4" aria-hidden />{t('pickupExecution.camera')}</Button>
    {camera && <CameraScan onScan={code => { change(setBarcode, code); setCamera(false) }} />}
    <label className="block text-sm">{t('directDelivery.recipientName')}
      <input className="input mt-1 w-full" maxLength={150} required disabled={busy} value={recipientName} onChange={e => change(setRecipientName, e.target.value)} />
    </label>
    <p className="text-sm">{t('pickupExecution.signature')}</p>
    <SignaturePad disabled={busy} onChange={value => { uploaded.current = null; change(setSignature, value) }} />
    <Button type="button" variant="outline" size="sm" disabled={busy || locating} loading={locating} onClick={captureLocation}><MapPin className="size-4" aria-hidden />{t('directDelivery.captureGps')}</Button>
    {locationMessage && <p role="status" className="text-xs text-slate-600">{locationMessage}</p>}
    <label className="block text-sm">{t('directDelivery.locationJustification')}
      <textarea className="input mt-1 w-full" rows={2} maxLength={500} required={!location} disabled={busy} value={justification} onChange={e => change(setJustification, e.target.value)} />
    </label>
    <p className="text-xs text-slate-500">{t('directDelivery.locationRule')}</p>
    {confirmation.isError && <p role="alert" className="rounded-lg bg-red-50 p-2 text-sm text-red-700">{errorMessage(confirmation.error)}</p>}
    <Button type="submit" size="sm" disabled={!valid || busy || locating} loading={busy}>{t('directDelivery.confirmDelivery')}</Button>
  </form>
}
