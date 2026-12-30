import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Info } from 'lucide-react'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { useAssignMission } from './api'
import { useTenant } from '@/lib/useTenant'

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
  const { membership } = useTenant()
  const linked = ['PICKUP', 'DELIVERY'].includes(mission.type) && mission.parcelCount > 0 && !!mission.transportLegId
  const scope = membership?.role === 'DISPATCHER' ? membership.agencyId : null
  const candidates = drivers.filter((d) => linked
    ? d.employeeStatus === 'ACTIVE' && d.availability === 'AVAILABLE' && d.licenseExpiry >= mission.scheduledDate
      && (!scope || d.agencyId === scope)
    : d.licenseValid && d.employeeStatus !== 'DISABLED')

  const [driverId, setDriverId] = useState(
    () => mission.assignment?.driverId ?? (candidates.find((d) => d.availability === 'AVAILABLE') ?? candidates[0])?.id ?? '',
  )
  const [vehicleId, setVehicleId] = useState(() => mission.assignment?.vehicleId ?? '')
  const [direct, setDirect] = useState(false)
  const driver = candidates.find((d) => d.id === driverId)
  const usable = vehicles.filter((v) => linked
    ? !v.archivedAt && (!scope || v.agencyId === scope)
      && (v.status === 'AVAILABLE' || (v.status === 'IN_USE' && v.id === driver?.currentVehicleId))
      && (!v.insuranceExpiry || v.insuranceExpiry >= mission.scheduledDate)
      && (!v.inspectionExpiry || v.inspectionExpiry >= mission.scheduledDate)
    : v.assignable || v.id === mission.assignment?.vehicleId)
  const selectedVehicle = vehicleId || driver?.currentVehicleId
  const validVehicle = !linked || usable.some((v) => v.id === selectedVehicle)

  return (
    <form
      className="space-y-4"
      onSubmit={(e) => {
        e.preventDefault()
        assign.mutate({ mission, driver, vehicleId: linked ? selectedVehicle : vehicleId, directAcceptance: !linked && direct })
      }}
    >
      {mission.assignment && (
        <p className="rounded-lg bg-amber-50 px-3 py-2 text-[13px] text-amber-800">
          {t('dispatch.reassignHint', { name: mission.assignment.driverName })}
        </p>
      )}
      <Field label={t('dispatch.driver')}>
        <select className="input" value={driverId} onChange={(e) => { setDriverId(e.target.value); if (linked) setVehicleId('') }} required>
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
      {linked ? <p className="text-sm text-slate-600">{t('dispatch.pickupAcceptanceRequired')}</p> : <label className="flex items-start gap-2 text-sm">
        <input type="checkbox" className="mt-0.5 size-4 accent-brand" checked={direct} onChange={(e) => setDirect(e.target.checked)} />
        <span>{t('dispatch.directAcceptance')}<span className="block text-xs text-slate-500">{t('dispatch.directAcceptanceHint')}</span></span>
      </label>}
      <p className="flex gap-2 text-xs text-slate-500"><Info className="size-4 shrink-0" aria-hidden />{t('dispatch.assignHelp')}</p>
      <FormError error={assign.error} />
      <div className="-mx-6 -mb-5 flex justify-end gap-2 border-t border-line px-6 py-4">
        <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="submit" loading={assign.isPending} disabled={!driver || !validVehicle}>{t('dispatch.assign')}</Button>
      </div>
    </form>
  )
}
