import { useEffect } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { useTranslation } from 'react-i18next'
import { RotateCcw } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { tenantApi } from '@/api/endpoints'
import { keys } from '@/api/queryClient'
import { applyServerErrors } from '@/lib/formErrors'
import { useApiMutation } from '@/lib/useApiMutation'
import { useFieldError } from '@/lib/useFieldError'
import { formatDate } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useSession } from '@/features/auth/useSession'
import i18n from '@/i18n'

const CURRENCIES = ['MAD', 'EUR', 'USD']
const TIMEZONES = ['Africa/Casablanca', 'Europe/Paris', 'UTC']

const schema = z.object({
  defaultCurrency: z.string().regex(/^[A-Z]{3}$/, 'validation.currency'),
  timezone: z.string().min(1, 'validation.required').max(50),
  defaultLocale: z.enum(['fr', 'ar', 'en']),
  autoAcceptBookings: z.boolean().default(false),
})

/**
 * Paramètres de l'entreprise (PUT /settings) et suivi du dossier d'inscription
 * (resoumission si REJECTED). ADMIN uniquement.
 */
export default function SettingsPage() {
  const { t } = useTranslation()
  const { tenantId } = useTenant()
  const { loadProfile } = useSession()
  const tenant = useQuery({ queryKey: keys.tenant(tenantId), queryFn: () => tenantApi.get(tenantId) })
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)
  const save = useApiMutation({
    mutationFn: (body) => tenantApi.updateSettings(tenantId, body),
    invalidate: [keys.tenant(tenantId)],
    successMessage: () => i18n.t('settings.saved'),
    silentErrors: true,
  })
  const resubmit = useApiMutation({
    mutationFn: () => tenantApi.resubmit(tenantId, tenant.data?.name),
    invalidate: [keys.tenant(tenantId)],
    successMessage: () => i18n.t('settings.resubmitted'),
    onSuccess: () => loadProfile(),
  })

  useEffect(() => {
    if (tenant.data) {
      const d = tenant.data
      reset({ defaultCurrency: d.defaultCurrency ?? 'MAD', timezone: d.timezone ?? 'Africa/Casablanca', defaultLocale: d.defaultLocale ?? 'fr', autoAcceptBookings: !!d.autoAcceptBookings })
    }
  }, [tenant.data, reset])

  if (tenant.isPending) return <Skeleton className="h-96 rounded-2xl" />
  if (tenant.isError) return <Card><ErrorState error={tenant.error} onRetry={tenant.refetch} /></Card>
  const d = tenant.data

  return (
    <>
      <PageHeader title={t('settings.title')} subtitle={t('settings.subtitle')} />
      <div className="grid gap-5 xl:grid-cols-[1fr_360px]">
        <Card title={t('settings.preferences')}>
          <form noValidate className="grid gap-4 sm:grid-cols-2" onSubmit={handleSubmit((v) => save.mutate(v, { onError: (e) => applyServerErrors(e, setError) }))}>
            <Field label={t('settings.currency')} error={err('defaultCurrency')}>
              <select className="input" {...register('defaultCurrency')}>{CURRENCIES.map((c) => <option key={c}>{c}</option>)}</select>
            </Field>
            <Field label={t('settings.timezone')} error={err('timezone')}>
              <select className="input" {...register('timezone')}>{TIMEZONES.map((z) => <option key={z}>{z}</option>)}</select>
            </Field>
            <Field label={t('settings.locale')} error={err('defaultLocale')}>
              <select className="input" {...register('defaultLocale')}>
                <option value="fr">Français</option><option value="ar">العربية</option><option value="en">English</option>
              </select>
            </Field>
            <label className="flex items-start gap-2 self-end pb-2 text-sm">
              <input type="checkbox" className="mt-0.5 size-4 accent-brand" {...register('autoAcceptBookings')} />
              <span>{t('settings.autoAccept')}<span className="block text-xs text-slate-500">{t('settings.autoAcceptHint')}</span></span>
            </label>
            <FormError error={save.error} className="sm:col-span-2" />
            <div className="flex justify-end border-t border-line pt-4 sm:col-span-2">
              <Button type="submit" loading={save.isPending}>{t('common.save')}</Button>
            </div>
          </form>
        </Card>
        <Card title={t('settings.company')}>
          <dl className="space-y-3 text-[13.5px]">
            <div><dt className="text-xs text-slate-500">{t('settings.name')}</dt><dd className="font-semibold">{d.name}</dd></div>
            <div><dt className="text-xs text-slate-500">{t('common.status')}</dt><dd><StatusBadge domain="tenant" value={d.status} /></dd></div>
            <div><dt className="text-xs text-slate-500">{t('settings.submittedAt')}</dt><dd>{formatDate(d.submittedAt)}</dd></div>
            <div><dt className="text-xs text-slate-500">{t('settings.activatedAt')}</dt><dd>{formatDate(d.activatedAt)}</dd></div>
            {d.rejectionReason && <div className="rounded-lg bg-red-50 p-3 text-red-800"><dt className="text-xs">{t('settings.rejectionReason')}</dt><dd>{d.rejectionReason}</dd></div>}
          </dl>
          {d.status === 'REJECTED' && (
            <>
              <Button className="mt-4 w-full" loading={resubmit.isPending} onClick={() => resubmit.mutate()}><RotateCcw className="size-4" aria-hidden />{t('settings.resubmit')}</Button>
              <FormError error={resubmit.error} className="mt-3" />
            </>
          )}
        </Card>
      </div>
    </>
  )
}
