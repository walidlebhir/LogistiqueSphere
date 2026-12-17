import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useTranslation } from 'react-i18next'
import { PageHeader } from '@/components/ui/PageHeader'
import { Card } from '@/components/ui/Card'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { authApi } from '@/api/endpoints'
import { LANGUAGES } from '@/i18n'
import { applyServerErrors } from '@/lib/formErrors'
import { useApiMutation } from '@/lib/useApiMutation'
import { useFieldError } from '@/lib/useFieldError'
import { useAuthStore } from '@/stores/authStore'
import { useUiStore } from '@/stores/uiStore'

const profileSchema = z.object({
  firstName: z.string().trim().min(1, 'validation.required').max(100),
  lastName: z.string().trim().min(1, 'validation.required').max(100),
  phone: z.string().trim().max(30).optional(),
  locale: z.enum(['fr', 'ar', 'en']),
})

const passwordSchema = z
  .object({
    currentPassword: z.string().min(1, 'validation.required'),
    newPassword: z.string().min(10, 'validation.password').max(200),
    confirm: z.string(),
  })
  .refine((v) => v.newPassword === v.confirm, { path: ['confirm'], message: 'validation.passwordMatch' })

/** Mon compte : identité (PUT /auth/me) et mot de passe (POST /auth/password). */
export default function AccountPage() {
  const { t } = useTranslation()
  return (
    <>
      <PageHeader title={t('account.title')} subtitle={t('account.subtitle')} />
      <div className="grid gap-5 lg:grid-cols-2">
        <ProfileForm />
        <PasswordForm />
      </div>
    </>
  )
}

function ProfileForm() {
  const { t, i18n } = useTranslation()
  const user = useAuthStore((s) => s.user)
  const setUser = useAuthStore((s) => s.setUser)
  const setLanguage = useUiStore((s) => s.setLanguage)
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(profileSchema) })
  const err = useFieldError(formState)

  useEffect(() => {
    if (user) reset({ firstName: user.firstName ?? '', lastName: user.lastName ?? '', phone: user.phone ?? '', locale: user.locale ?? 'fr' })
  }, [user, reset])

  const save = useApiMutation({
    mutationFn: (body) => authApi.updateMe(body),
    successMessage: () => t('common.saved'),
    silentErrors: true,
    onSuccess: (u) => {
      setUser(u)
      // La langue du profil devient la langue de l'interface (préférence utilisateur > tenant > navigateur).
      setLanguage(u.locale)
      i18n.changeLanguage(u.locale)
    },
  })

  return (
    <Card title={t('account.identity')}>
      <form noValidate className="grid gap-4 sm:grid-cols-2" onSubmit={handleSubmit((v) => save.mutate(v, { onError: (e) => applyServerErrors(e, setError) }))}>
        <Field label={t('account.firstName')} error={err('firstName')}><input className="input" {...register('firstName')} /></Field>
        <Field label={t('account.lastName')} error={err('lastName')}><input className="input" {...register('lastName')} /></Field>
        <Field label={t('auth.email')}><input className="input" dir="ltr" value={user?.email ?? ''} disabled readOnly /></Field>
        <Field label={t('account.phone')} error={err('phone')}><input type="tel" className="input" dir="ltr" {...register('phone')} /></Field>
        <Field label={t('common.language')} error={err('locale')}>
          <select className="input" {...register('locale')}>
            {LANGUAGES.map((l) => <option key={l.code} value={l.code}>{l.name}</option>)}
          </select>
        </Field>
        <FormError error={save.error} className="sm:col-span-2" />
        <div className="flex justify-end sm:col-span-2"><Button type="submit" loading={save.isPending}>{t('common.save')}</Button></div>
      </form>
    </Card>
  )
}

function PasswordForm() {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(passwordSchema) })
  const err = useFieldError(formState)
  const change = useApiMutation({
    mutationFn: ({ currentPassword, newPassword }) => authApi.changePassword({ currentPassword, newPassword }),
    successMessage: () => t('account.passwordChanged'),
    silentErrors: true,
    onSuccess: () => reset({ currentPassword: '', newPassword: '', confirm: '' }),
  })
  return (
    <Card title={t('account.passwordTitle')}>
      <form noValidate className="space-y-4" onSubmit={handleSubmit((v) => change.mutate(v, { onError: (e) => applyServerErrors(e, setError) }))}>
        <Field label={t('account.currentPassword')} error={err('currentPassword')}>
          <input type="password" className="input" autoComplete="current-password" {...register('currentPassword')} />
        </Field>
        <Field label={t('account.newPassword')} error={err('newPassword')} hint={t('validation.password')}>
          <input type="password" className="input" autoComplete="new-password" {...register('newPassword')} />
        </Field>
        <Field label={t('account.confirmPassword')} error={err('confirm')}>
          <input type="password" className="input" autoComplete="new-password" {...register('confirm')} />
        </Field>
        <FormError error={change.error} />
        <div className="flex justify-end"><Button type="submit" loading={change.isPending}>{t('account.changePassword')}</Button></div>
      </form>
    </Card>
  )
}
