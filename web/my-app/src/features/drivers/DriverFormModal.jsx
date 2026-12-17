import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useTranslation } from 'react-i18next'
import { Modal } from '@/components/ui/Modal'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { LICENSE_CATEGORIES, SKILLS, useSaveDriver } from './api'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

const schema = z.object({
  employeeId: z.string().optional(),
  licenseNumber: z.string().trim().max(50).optional(),
  licenseCategories: z.array(z.string()).default([]),
  licenseExpiry: z.string().optional(),
  skills: z.array(z.string()).default([]),
})

/**
 * Dossier chauffeur : création (POST /drivers à partir d'un employé de rôle DRIVER)
 * ou modification (PUT /drivers/{id} avec version).
 * `candidates` : employés DRIVER sans dossier (liste réservée à l'ADMIN) ; sinon saisie de l'identifiant.
 * Erreurs gérées : EMPLOYEE_NOT_DRIVER, DRIVER_ALREADY_EXISTS, INVALID_LICENSE_CATEGORY, LICENSE_CATEGORY_MISMATCH, STALE_VERSION.
 */
export function DriverFormModal({ open, driver, candidates, tenantId, onClose }) {
  const { t } = useTranslation()
  const editing = !!driver
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)
  const save = useSaveDriver(tenantId, onClose)

  useEffect(() => {
    if (!open) return
    save.reset()
    reset(
      driver
        ? { licenseNumber: driver.licenseNumber ?? '', licenseCategories: driver.licenseCategories ?? [], licenseExpiry: driver.licenseExpiry ?? '', skills: driver.skills ?? [] }
        : { employeeId: candidates?.[0]?.id ?? '', licenseNumber: '', licenseCategories: ['B'], licenseExpiry: '', skills: [] },
    )
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, driver])

  const onSubmit = (v) => {
    if (!editing && !UUID.test(v.employeeId ?? '')) {
      setError('employeeId', { message: 'validation.uuid' })
      return
    }
    const body = { licenseNumber: v.licenseNumber || null, licenseCategories: v.licenseCategories, licenseExpiry: v.licenseExpiry || null, skills: v.skills }
    save.mutate({ driver, body: editing ? body : { ...body, employeeId: v.employeeId } }, { onError: (e) => applyServerErrors(e, setError) })
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      width="max-w-xl"
      title={editing ? t('drivers.editTitle', { name: driver.fullName }) : t('drivers.createTitle')}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" form="driver-form" loading={save.isPending}>{t('common.save')}</Button>
        </>
      }
    >
      <form id="driver-form" noValidate onSubmit={handleSubmit(onSubmit)} className="grid gap-4 sm:grid-cols-2">
        {!editing && (
          candidates ? (
            <Field label={t('drivers.employee')} error={err('employeeId')} hint={candidates.length ? t('drivers.employeeHint') : t('drivers.noCandidate')} className="sm:col-span-2">
              <select className="input" {...register('employeeId')}>
                {candidates.map((e) => <option key={e.id} value={e.id}>{e.fullName} · {e.email} · {t(`status.employee.${e.status}`)}</option>)}
              </select>
            </Field>
          ) : (
            <Field label={t('drivers.employeeId')} error={err('employeeId')} hint={t('drivers.employeeIdHint')} className="sm:col-span-2">
              <input className="input font-mono" dir="ltr" placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" {...register('employeeId')} />
            </Field>
          )
        )}
        <Field label={t('drivers.licenseNumber')} error={err('licenseNumber')}>
          <input className="input font-mono" dir="ltr" placeholder="B-123456" {...register('licenseNumber')} />
        </Field>
        <Field label={t('drivers.licenseExpiry')} error={err('licenseExpiry')}>
          <input type="date" className="input" {...register('licenseExpiry')} />
        </Field>
        <fieldset className="sm:col-span-2">
          <legend className="label">{t('drivers.licenseCategories')}</legend>
          <div className="flex flex-wrap gap-4">
            {LICENSE_CATEGORIES.map((c) => (
              <label key={c} className="flex items-center gap-2 text-sm font-mono">
                <input type="checkbox" value={c} className="size-4 accent-brand" {...register('licenseCategories')} />{c}
              </label>
            ))}
          </div>
        </fieldset>
        <fieldset className="sm:col-span-2">
          <legend className="label">{t('drivers.skills')}</legend>
          <div className="flex flex-wrap gap-4">
            {SKILLS.map((s) => (
              <label key={s} className="flex items-center gap-2 text-sm">
                <input type="checkbox" value={s} className="size-4 accent-brand" {...register('skills')} />{t(`drivers.skill.${s}`)}
              </label>
            ))}
          </div>
        </fieldset>
        <FormError error={save.error} className="sm:col-span-2" />
      </form>
    </Modal>
  )
}
