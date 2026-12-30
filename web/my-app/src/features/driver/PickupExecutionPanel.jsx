import { useEffect, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { Camera, CheckCircle2 } from 'lucide-react'
import { myMissionsApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { Button } from '@/components/ui/Button'
import { errorMessage } from '@/lib/errorMessage'

/** Verification is non-mutating; only confirm creates custody and tracking. */
export function PickupExecutionPanel({ tenantId, mission }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const [barcode, setBarcode] = useState('')
  const [condition, setCondition] = useState('GOOD')
  const [verified, setVerified] = useState(false)
  const [camera, setCamera] = useState(false)
  const [kind, setKind] = useState('RECOVERY_PHOTO')
  const [recovery, setRecovery] = useState(null)
  const [damage, setDamage] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [done, setDone] = useState(false)
  const intent = useRef(null)
  const uploadCache = useRef({})
  const resetIntent = () => { intent.current = null }
  const resetScan = () => { resetIntent(); setVerified(false); setError(null) }
  const changeCode = (code) => { setBarcode(code); resetScan() }
  const chooseKind = (value) => { setKind(value); setRecovery(null); uploadCache.current.recovery = null; resetIntent() }
  const chooseRecovery = (file) => { setRecovery(file); uploadCache.current.recovery = null; resetIntent() }
  const chooseDamage = (file) => { setDamage(file); uploadCache.current.damage = null; resetIntent() }

  const verify = async () => {
    setBusy(true); setError(null); setVerified(false)
    try {
      const response = await myMissionsApi.verifyPickup(tenantId, mission.id, { barcode: barcode.trim(), condition })
      setVerified(response.matched === true)
      resetIntent()
    } catch (e) { setError(e) } finally { setBusy(false) }
  }

  const confirm = async () => {
    setBusy(true); setError(null)
    try {
      if (!intent.current) {
        const cache = uploadCache.current
        if (!cache.recovery) cache.recovery = (await myMissionsApi.uploadPickupProof(tenantId, mission.id, kind, recovery)).id
        if (condition === 'DAMAGED' && !cache.damage) cache.damage = (await myMissionsApi.uploadPickupProof(tenantId, mission.id, 'DAMAGE_PHOTO', damage)).id
        intent.current = {
          key: crypto.randomUUID(),
          body: { barcode: barcode.trim(), condition, recoveryProofId: cache.recovery,
            damagePhotoId: condition === 'DAMAGED' ? cache.damage : null, occurredAt: new Date().toISOString() },
        }
      }
      const { key, body } = intent.current
      await myMissionsApi.confirmPickup(tenantId, mission.id, body, key)
      setDone(true)
      await Promise.all([all.myMissions(tenantId), keys.driverMe(tenantId), all.missions(tenantId), all.pickupPlanning(tenantId),
        all.overview(tenantId)].map(queryKey => qc.invalidateQueries({ queryKey })))
    } catch (e) {
      setError(e) // preserve the exact key and body after an ambiguous network error
    } finally { setBusy(false) }
  }

  if (done) return <p className="mt-3 rounded-lg bg-green-50 p-3 text-sm font-semibold text-green-700">{t('pickupExecution.completed')}</p>
  return (
    <fieldset disabled={busy} className="mt-3 space-y-3 rounded-xl border border-line p-3">
      <legend className="px-1 text-sm font-semibold">{t('pickupExecution.title')}</legend>
      <label className="block text-sm font-medium">{t('pickupExecution.barcode')}
        <input dir="ltr" className="input mt-1 w-full" maxLength={40} value={barcode}
          onChange={(e) => changeCode(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter' && barcode.trim()) { e.preventDefault(); verify() } }} />
      </label>
      <div className="flex flex-wrap gap-2">
        <Button size="sm" variant="outline" onClick={() => setCamera(c => !c)}><Camera className="size-4" aria-hidden />{t('pickupExecution.camera')}</Button>
        <Button size="sm" disabled={!barcode.trim()} loading={busy && !verified} onClick={verify}>{t('pickupExecution.verify')}</Button>
      </div>
      {camera && <CameraScan onScan={(code) => { changeCode(code); setCamera(false) }} />}
      <label className="block text-sm font-medium">{t('pickupExecution.condition')}
        <select className="input mt-1 w-full" value={condition} onChange={(e) => { setCondition(e.target.value); resetScan() }}>
          <option value="GOOD">{t('pickupExecution.good')}</option>
          <option value="DAMAGED">{t('pickupExecution.damaged')}</option>
        </select>
      </label>
      {verified && <>
        <p className="flex items-center gap-2 text-sm font-medium text-green-700"><CheckCircle2 className="size-4" aria-hidden />{t('pickupExecution.matched')}</p>
        <label className="block text-sm font-medium">{t('pickupExecution.proof')}
          <select className="input mt-1 w-full" value={kind} onChange={(e) => chooseKind(e.target.value)}>
            <option value="RECOVERY_PHOTO">{t('pickupExecution.photo')}</option>
            <option value="RECOVERY_SIGNATURE">{t('pickupExecution.signature')}</option>
          </select>
        </label>
        {kind === 'RECOVERY_SIGNATURE'
          ? <SignaturePad onChange={chooseRecovery} />
          : <input className="input w-full" type="file" accept="image/png,image/jpeg" capture="environment" aria-label={t('pickupExecution.photo')} onChange={(e) => chooseRecovery(e.target.files?.[0] ?? null)} />}
        {condition === 'DAMAGED' && <label className="block text-sm font-medium">{t('pickupExecution.damagePhoto')}
          <input className="input mt-1 w-full" type="file" accept="image/png,image/jpeg" capture="environment" onChange={(e) => chooseDamage(e.target.files?.[0] ?? null)} />
        </label>}
        <Button disabled={!recovery || (condition === 'DAMAGED' && !damage)} loading={busy} onClick={confirm}>{t('pickupExecution.confirm')}</Button>
      </>}
      {error && <p role="alert" className="rounded-lg bg-red-50 p-2 text-sm text-red-700">{errorMessage(error)}</p>}
    </fieldset>
  )
}

export function CameraScan({ onScan }) {
  const { t } = useTranslation()
  const video = useRef(null)
  const onScanRef = useRef(onScan)
  const [unavailable, setUnavailable] = useState(false)
  useEffect(() => { onScanRef.current = onScan }, [onScan])
  useEffect(() => {
    let stopped = false, stream, timer
    const open = async () => {
      try {
        if (!globalThis.BarcodeDetector || !navigator.mediaDevices?.getUserMedia) throw new Error('unsupported')
        const detector = new globalThis.BarcodeDetector({ formats: ['qr_code', 'code_128'] })
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
        if (stopped) { stream.getTracks().forEach(track => track.stop()); return }
        video.current.srcObject = stream
        await video.current.play()
        const tick = async () => {
          if (stopped) return
          try {
            const values = await detector.detect(video.current)
            if (!stopped && values[0]?.rawValue) { onScanRef.current(values[0].rawValue); return }
          } catch { /* keep scanning until the video is ready */ }
          if (!stopped) timer = setTimeout(tick, 250)
        }
        tick()
      } catch { if (!stopped) setUnavailable(true) }
    }
    open()
    return () => { stopped = true; clearTimeout(timer); stream?.getTracks().forEach(track => track.stop()) }
  }, [])
  return unavailable ? <p className="text-sm text-slate-600">{t('pickupExecution.cameraFallback')}</p>
    : <video ref={video} className="max-h-56 w-full rounded-lg bg-slate-900" playsInline muted aria-label={t('pickupExecution.camera')} />
}

export function SignaturePad({ onChange, disabled = false }) {
  const { t } = useTranslation()
  const canvas = useRef(null)
  const drawing = useRef(false)
  const changed = useRef(false)
  const point = (e) => {
    const r = canvas.current.getBoundingClientRect()
    return [(e.clientX - r.left) * canvas.current.width / r.width, (e.clientY - r.top) * canvas.current.height / r.height]
  }
  const finish = () => {
    if (!drawing.current) return
    drawing.current = false
    if (changed.current) canvas.current.toBlob(onChange, 'image/png')
  }
  return <div className="space-y-2">
    <canvas ref={canvas} width={600} height={200} className="h-28 w-full touch-none rounded border border-line bg-white"
      aria-label={t('pickupExecution.signature')}
      onPointerDown={(e) => {
        if (disabled) return
        const ctx = canvas.current.getContext('2d')
        e.currentTarget.setPointerCapture(e.pointerId)
        ctx.beginPath(); ctx.moveTo(...point(e)); ctx.strokeStyle = '#0f172a'; ctx.lineWidth = 4; ctx.lineCap = 'round'
        drawing.current = true
      }}
      onPointerMove={(e) => {
        if (!drawing.current) return
        const ctx = canvas.current.getContext('2d'); ctx.lineTo(...point(e)); ctx.stroke(); changed.current = true
      }} onPointerUp={finish} onPointerCancel={finish} />
    <Button type="button" size="sm" variant="outline" disabled={disabled} onClick={() => { canvas.current.getContext('2d').clearRect(0, 0, 600, 200); changed.current = false; onChange(null) }}>{t('pickupExecution.clearSignature')}</Button>
  </div>
}
