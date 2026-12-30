import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Camera } from 'lucide-react'
import { myMissionsApi } from '@/api/endpoints'
import { all, keys } from '@/api/queryClient'
import { Button } from '@/components/ui/Button'
import { errorMessage } from '@/lib/errorMessage'
import { CameraScan } from './PickupExecutionPanel'
import { DeliveryExecutionPanel } from './DeliveryExecutionPanel'

export function DeliveryLoadPanel({ tenantId, mission }) {
  const { t } = useTranslation()
  const qc = useQueryClient()
  const [barcode, setBarcode] = useState('')
  const [camera, setCamera] = useState(false)
  const intent = useRef(null)
  const scan = useMutation({
    mutationFn: () => {
      if (!intent.current) intent.current = { key: crypto.randomUUID(), body: { barcode: barcode.trim(), occurredAt: new Date().toISOString() } }
      return myMissionsApi.scanLoad(tenantId, mission.id, intent.current.body, intent.current.key)
    },
    onSuccess: async () => {
      setCamera(false)
      await Promise.all([all.myMissions(tenantId), all.missions(tenantId), keys.mission(tenantId, mission.id),
        all.overview(tenantId)].map(queryKey => qc.invalidateQueries({ queryKey })))
    },
  })
  const changeCode = value => { setBarcode(value); intent.current = null; scan.reset() }
  const loaded = scan.isSuccess || mission.scannedParcelCount > 0
  if (loaded) return <DeliveryExecutionPanel tenantId={tenantId} mission={mission} />
  return <form className="mt-3 space-y-3 rounded-xl border border-line p-3" onSubmit={e => { e.preventDefault(); if (barcode.trim() && !scan.isPending) scan.mutate() }}>
    <p className="text-sm font-semibold">{t('directDelivery.load')}</p>
    <label className="block text-sm">{t('pickupExecution.barcode')}
      <input dir="ltr" className="input mt-1 w-full" maxLength={40} value={barcode} disabled={scan.isPending}
        onChange={e => changeCode(e.target.value)} required />
    </label>
    <div className="flex flex-wrap gap-2">
      <Button type="button" size="sm" variant="outline" disabled={scan.isPending} onClick={() => setCamera(x => !x)}><Camera className="size-4" aria-hidden />{t('pickupExecution.camera')}</Button>
      <Button type="submit" size="sm" disabled={!barcode.trim()} loading={scan.isPending}>{t('directDelivery.confirmLoad')}</Button>
    </div>
    {camera && <CameraScan onScan={code => { changeCode(code); setCamera(false) }} />}
    {scan.isError && <p role="alert" className="rounded-lg bg-red-50 p-2 text-sm text-red-700">{errorMessage(scan.error)}</p>}
  </form>
}
