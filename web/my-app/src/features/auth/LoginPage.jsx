import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { useTranslation } from 'react-i18next'
import { Lock } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { env } from '@/config/env'
import { useFieldError } from '@/lib/useFieldError'
import { useAuthStore } from '@/stores/authStore'
import { AuthShell } from './AuthShell'
import { landingPath, useSession } from './useSession'

/** Comptes du profil dev du backend (R__dev_seed_transporteur.sql) : identiques en mode simulé. */
const DEMO_ACCOUNTS = [
  ...['admin', 'dispatch', 'flotte', 'agent', 'compta', 'commercial', 'chauffeur1'].map((u) => `${u}@atlas.test`),
  // Clients professionnels (mode simulé) : propriétaire et membre de l'organisation « Souk Digital ».
  'pro@souk.test',
  'equipe@souk.test',
]
const DEMO_PASSWORD = 'motdepasse42'

const schema = z.object({
  email: z.email('validation.email'),
  password: z.string().min(1, 'validation.required'),
})

/** Connexion à l'espace Business (POST /api/v1/auth/login puis profil et rôles). */
export default function LoginPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const location = useLocation()
  const { login } = useSession()
  const user = useAuthStore((s) => s.user)
  const memberships = useAuthStore((s) => s.memberships)
  const [serverError, setServerError] = useState(null)

  const { register, handleSubmit, setValue, formState } = useForm({
    resolver: zodResolver(schema),
    defaultValues: { email: env.useMock ? DEMO_ACCOUNTS[0] : '', password: env.useMock ? DEMO_PASSWORD : '' },
  })
  const err = useFieldError(formState)

  if (user) return <Navigate to={location.state?.from ?? landingPath(memberships)} replace />

  const onSubmit = async ({ email, password }) => {
    setServerError(null)
    try {
      const ms = await login(email, password)
      navigate(location.state?.from ?? landingPath(ms), { replace: true })
    } catch (e) {
      setServerError(e.status === 401 ? { ...e, code: 'BAD_CREDENTIALS' } : e)
    }
  }

  return (
    <AuthShell icon={Lock} title={t('auth.title')} subtitle={t('auth.subtitle')}>
      <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
        <Field label={t('auth.email')} error={err('email')}>
          <input type="email" autoComplete="username" className="input" dir="ltr" {...register('email')} />
        </Field>
        <Field label={t('auth.password')} error={err('password')}>
          <input type="password" autoComplete="current-password" className="input" {...register('password')} />
        </Field>
        <FormError error={serverError} />
        <Button type="submit" className="w-full" loading={formState.isSubmitting}>{t('auth.submit')}</Button>
      </form>

      <p className="mt-6 text-center text-sm text-slate-500">
        {t('auth.noAccount')} <Link to="/inscription" className="font-semibold text-brand">{t('auth.registerLink')}</Link>
      </p>
      <p className="mt-2 text-center text-sm text-slate-500">
        {t('auth.noProAccount')} <Link to="/pro/inscription" className="font-semibold text-brand">{t('auth.registerProLink')}</Link>
      </p>

      {/* Comptes de démonstration : mêmes identifiants que le profil dev du backend */}
      <details className="mt-6 rounded-lg bg-canvas px-3 py-2 text-xs text-slate-500">
        <summary className="cursor-pointer font-semibold">{t('auth.demoAccounts', { password: DEMO_PASSWORD })}</summary>
        <ul className="mt-2 flex flex-wrap gap-1.5">
          {DEMO_ACCOUNTS.map((email) => (
            <li key={email}>
              <button
                type="button"
                className="rounded-md border border-line bg-white px-2 py-1 font-mono"
                onClick={() => {
                  setValue('email', email)
                  setValue('password', DEMO_PASSWORD)
                }}
              >
                {email.endsWith('@atlas.test') ? email.split('@')[0] : email}
              </button>
            </li>
          ))}
        </ul>
      </details>
    </AuthShell>
  )
}
