import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Info } from 'lucide-react'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { useAssignMission } from './api'

/**
 * Affecter (ou réaffecter) une mission à un chauffeur et un véhicule (POST /missions/{id}/assign).
 * Aide à la saisie : chauffeurs à permis valide, véhicules affectables, véhicule habituel présélectionné.
 * Le serveur reste juge : LICENSE_EXPIRED, LICENSE_CATEGORY_MISMATCH, VEHICLE_NOT_ASSIGNABLE, ASSIGNMENT_CONFLICT…
 */
export function AssignModal({ mission, drivers, vehicles, tenantId, onClose }) {
  const { t } = useTranslation()
  return (
    <Modal open={!!mission} onClose={onClose} title={mission ? t('dispatch.assignTitle', { label: mission.label ?? t(`status.mission.${mission.type}`) }) : ''}>
      {/* key : le formulaire repart de zéro pour chaque mission */}
      {mission && <AssignForm key={mission.id} mission={mission} drivers={drivers} vehicles={vehicles} tenantId={tenantId} onClose={onClose} />}
    </Modal>
  )
}

function AssignForm({ mission, drivers, vehicles, tenantId, onClose }) {
  const { t } = useTranslation()
  const assign = useAssignMission(tenantId, onClose)
  const candidates = drivers.filter((d) => d.licenseValid && d.employeeStatus !== 'DISABLED')
  const usable = vehicles.filter((v) => v.assignable || v.id === mission.assignment?.vehicleId)

  const [driverId, setDriverId] = useState(
    () => mission.assignment?.driverId ?? (candidates.find((d) => d.availability === 'AVAILABLE') ?? candidates[0])?.id ?? '',
  )
  const [vehicleId, setVehicleId] = useState(() => mission.assignment?.vehicleId ?? '')
  const [direct, setDirect] = useState(false)
  const driver = candidates.find((d) => d.id === driverId)

  return (
    <form
      className="space-y-4"
      onSubmit={(e) => {
        e.preventDefault()
        assign.mutate({ mission, driver, vehicleId, directAcceptance: direct })
      }}
    >
      {mission.assignment && (
        <p className="rounded-lg bg-amber-50 px-3 py-2 text-[13px] text-amber-800">
          {t('dispatch.reassignHint', { name: mission.assignment.driverName })}
        </p>
      )}
      <Field label={t('dispatch.driver')}>
        <select className="input" value={driverId} onChange={(e) => setDriverId(e.target.value)} required>
          <option value="" disabled>{t('dispatch.chooseDriver')}</option>
          {candidates.map((d) => (
            <option key={d.id} value={d.id}>
              {d.fullName} · {d.licenseCategories.join('/') || '—'} · {t(`status.availability.${d.availability}`)}
            </option>
          ))}
        </select>
      </Field>
      <Field label={t('dispatch.vehicle')} hint={t('dispatch.vehicleHint')}>
        <select className="input" value={vehicleId} onChange={(e) => setVehicleId(e.target.value)}>
          <option value="">{driver?.currentVehiclePlate ? t('dispatch.usualVehicle', { plate: driver.currentVehiclePlate }) : t('dispatch.chooseVehicle')}</option>
          {usable.map((v) => (
            <option key={v.id} value={v.id}>{v.plateNumber} · {v.label ?? t(`status.vehicleType.${v.type}`)} · {v.maxWeightKg} kg</option>
          ))}
        </select>
      </Field>
      <label className="flex items-start gap-2 text-sm">
        <input type="checkbox" className="mt-0.5 size-4 accent-brand" checked={direct} onChange={(e) => setDirect(e.target.checked)} />
        <span>{t('dispatch.directAcceptance')}<span className="block text-xs text-slate-500">{t('dispatch.directAcceptanceHint')}</span></span>
      </label>
      <p className="flex gap-2 text-xs text-slate-500"><Info className="size-4 shrink-0" aria-hidden />{t('dispatch.assignHelp')}</p>
      <FormError error={assign.error} />
      <div className="-mx-6 -mb-5 flex justify-end gap-2 border-t border-line px-6 py-4">
        <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="submit" loading={assign.isPending} disabled={!driver}>{t('dispatch.assign')}</Button>
      </div>
    </form>
  )
}
