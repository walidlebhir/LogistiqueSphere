import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { useAssignUsualVehicle } from './api'

/**
 * Véhicule habituel d'un chauffeur (PUT /drivers/{id}/vehicle) : présélectionné lors des affectations.
 * Le serveur refuse un véhicule incompatible avec le permis (LICENSE_CATEGORY_MISMATCH).
 */
export function UsualVehicleModal({ driver, vehicles, tenantId, onClose }) {
  const { t } = useTranslation()
  return (
    <Modal open={!!driver} onClose={onClose} title={driver ? t('drivers.usualVehicleTitle', { name: driver.fullName }) : ''}>
      {driver && <UsualVehicleForm key={driver.id} driver={driver} vehicles={vehicles} tenantId={tenantId} onClose={onClose} />}
    </Modal>
  )
}

function UsualVehicleForm({ driver, vehicles, tenantId, onClose }) {
  const { t } = useTranslation()
  const [vehicleId, setVehicleId] = useState(driver.currentVehicleId ?? '')
  const save = useAssignUsualVehicle(tenantId, onClose)
  return (
    <form
      className="space-y-4"
      onSubmit={(e) => {
        e.preventDefault()
        save.mutate({ driver, vehicleId })
      }}
    >
      <Field label={t('dispatch.vehicle')} hint={t('drivers.usualVehicleHint')}>
        <select className="input" value={vehicleId} onChange={(e) => setVehicleId(e.target.value)}>
          <option value="">{t('common.none')}</option>
          {vehicles.filter((v) => !v.archivedAt).map((v) => (
            <option key={v.id} value={v.id}>{v.plateNumber} · {v.label ?? ''} · {t(`status.vehicleType.${v.type}`)}</option>
          ))}
        </select>
      </Field>
      <FormError error={save.error} />
      <div className="-mx-6 -mb-5 flex justify-end gap-2 border-t border-line px-6 py-4">
        <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="submit" loading={save.isPending}>{t('common.save')}</Button>
      </div>
    </form>
  )
}
