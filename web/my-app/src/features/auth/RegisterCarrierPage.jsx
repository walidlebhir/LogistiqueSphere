import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { CircleCheck, Truck } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { authApi } from '@/api/endpoints'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { AuthShell } from './AuthShell'

/** RegisterRequest (POST /api/v1/carriers/register) : compte de l'administrateur + entreprise. */
const schema = z
  .object({
    legalName: z.string().trim().min(2, 'validation.required').max(200),
    displayName: z.string().trim().max(200).optional(),
    firstName: z.string().trim().min(1, 'validation.required').max(100),
    lastName: z.string().trim().min(1, 'validation.required').max(100),
    email: z.email('validation.email').max(255),
    phone: z.string().trim().max(30).optional(),
    password: z.string().min(10, 'validation.password').max(72),
    confirm: z.string(),
  })
  .refine((v) => v.password === v.confirm, { path: ['confirm'], message: 'validation.passwordMatch' })

/**
 * Inscription d'une entreprise de transport (spec 04 §2) : crée le compte ADMIN et un tenant
 * « en revue » ; l'espace est activé après validation par LogiFlow.
 */
export default function RegisterCarrierPage() {
  const { t, i18n } = useTranslation()
  const [done, setDone] = useState(null)
  const [serverError, setServerError] = useState(null)
  const { register, handleSubmit, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)

  const onSubmit = async ({ confirm: _confirm, ...values }) => {
    setServerError(null)
    try {
      setDone(await authApi.registerCarrier({ ...values, locale: i18n.language }))
    } catch (e) {
      if (!applyServerErrors(e, setError)) setServerError(e)
    }
  }

  if (done) {
    return (
      <AuthShell icon={CircleCheck} title={t('register.doneTitle')} subtitle={t('register.doneText')}>
        <Link to="/login"><Button className="w-full">{t('auth.submit')}</Button></Link>
      </AuthShell>
    )
  }

  return (
    <AuthShell icon={Truck} title={t('register.title')} subtitle={t('register.subtitle')} wide>
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="grid gap-4 sm:grid-cols-2">
        <Field label={t('register.legalName')} error={err('legalName')} className="sm:col-span-2">
          <input className="input" autoComplete="organization" {...register('legalName')} />
        </Field>
        <Field label={t('register.displayName')} error={err('displayName')} className="sm:col-span-2">
          <input className="input" {...register('displayName')} />
        </Field>
        <Field label={t('account.firstName')} error={err('firstName')}>
          <input className="input" autoComplete="given-name" {...register('firstName')} />
        </Field>
        <Field label={t('account.lastName')} error={err('lastName')}>
          <input className="input" autoComplete="family-name" {...register('lastName')} />
        </Field>
        <Field label={t('auth.email')} error={err('email')}>
          <input type="email" className="input" dir="ltr" autoComplete="email" {...register('email')} />
        </Field>
        <Field label={t('account.phone')} error={err('phone')}>
          <input type="tel" className="input" dir="ltr" autoComplete="tel" {...register('phone')} />
        </Field>
        <Field label={t('auth.password')} error={err('password')} hint={t('validation.password')}>
          <input type="password" className="input" autoComplete="new-password" {...register('password')} />
        </Field>
        <Field label={t('account.confirmPassword')} error={err('confirm')}>
          <input type="password" className="input" autoComplete="new-password" {...register('confirm')} />
        </Field>
        <FormError error={serverError} className="sm:col-span-2" />
        <Button type="submit" className="sm:col-span-2" loading={formState.isSubmitting}>{t('register.submit')}</Button>
      </form>
      <p className="mt-6 text-center text-sm text-slate-500">
        {t('register.haveAccount')} <Link to="/login" className="font-semibold text-brand">{t('auth.submit')}</Link>
      </p>
    </AuthShell>
  )
}
