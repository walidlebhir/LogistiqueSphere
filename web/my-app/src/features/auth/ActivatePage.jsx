import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useNavigate, useSearchParams } from 'react-router'
import { useTranslation } from 'react-i18next'
import { KeyRound } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { AuthShell } from './AuthShell'
import { useSession } from './useSession'

const schema = z
  .object({
    firstName: z.string().trim().min(1, 'validation.required').max(100),
    lastName: z.string().trim().min(1, 'validation.required').max(100),
    password: z.string().min(10, 'validation.password').max(200),
    confirm: z.string(),
  })
  .refine((v) => v.password === v.confirm, { path: ['confirm'], message: 'validation.passwordMatch' })

/**
 * Activation d'un compte invité (lien de l'e-mail : /activation?token=…) :
 * POST /api/v1/auth/activate, puis l'utilisateur accepte l'invitation sur la page des espaces.
 */
export default function ActivatePage() {
  const { t } = useTranslation()
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const navigate = useNavigate()
  const { activate } = useSession()
  const [serverError, setServerError] = useState(null)
  const { register, handleSubmit, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)

  const onSubmit = async ({ confirm: _confirm, ...values }) => {
    setServerError(null)
    try {
      await activate({ ...values, token })
      navigate('/espaces', { replace: true })
    } catch (e) {
      if (!applyServerErrors(e, setError)) setServerError(e)
    }
  }

  return (
    <AuthShell icon={KeyRound} title={t('activate.title')} subtitle={t('activate.subtitle')}>
      {!token ? (
        <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-red-700">{t('activate.missingToken')}</p>
      ) : (
        <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label={t('account.firstName')} error={err('firstName')}>
              <input className="input" autoComplete="given-name" {...register('firstName')} />
            </Field>
            <Field label={t('account.lastName')} error={err('lastName')}>
              <input className="input" autoComplete="family-name" {...register('lastName')} />
            </Field>
          </div>
          <Field label={t('auth.password')} error={err('password')} hint={t('validation.password')}>
            <input type="password" className="input" autoComplete="new-password" {...register('password')} />
          </Field>
          <Field label={t('account.confirmPassword')} error={err('confirm')}>
            <input type="password" className="input" autoComplete="new-password" {...register('confirm')} />
          </Field>
          <FormError error={serverError} />
          <Button type="submit" className="w-full" loading={formState.isSubmitting}>{t('activate.submit')}</Button>
        </form>
      )}
    </AuthShell>
  )
}
