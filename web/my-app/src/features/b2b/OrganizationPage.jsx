import { useEffect } from 'react'
import { Building2, FileBadge, Info, Lock, Mail, MapPin, Receipt, ShieldCheck, Undo2 } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Badge } from '@/components/ui/Badge'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { initials } from '@/lib/format'
import { useAuthStore } from '@/stores/authStore'
import { BUSINESS_TYPES, useOrganization, useUpdateOrganization } from './api'
import { useIsOwner } from './ProLayout'

const schema = z.object({
  legalName: z.string().trim().min(2, 'validation.required').max(200),
  taxId: z.string().trim().regex(/^\d{15}$/, 'validation.ice'),
  billingEmail: z.union([z.literal(''), z.email('validation.email').max(255)]),
  businessType: z.enum(BUSINESS_TYPES),
  line1: z.string().trim().min(1, 'validation.required').max(255),
  city: z.string().trim().min(1, 'validation.required').max(100),
  postalCode: z.string().trim().max(20).optional(),
})

const FIELD_MAP = { 'billingAddress.line1': 'line1', 'billingAddress.city': 'city', 'billingAddress.postalCode': 'postalCode' }

/**
 * Fiche de l'organisation cliente (US-B2B-01 CA4) : raison sociale, ICE, facturation, type d'activité.
 * Lecture pour tous les membres ; modification par le propriétaire uniquement (403 OWNER_REQUIRED).
 */
export default function OrganizationPage() {
  const { t } = useTranslation()
  const owner = useIsOwner()
  const org = useOrganization()
  const setCustomer = useAuthStore((s) => s.setCustomer)
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(schema) })
  const err = useFieldError(formState)
  // PUT renvoie le profil client à jour (nom de l'organisation affiché dans la barre latérale).
  const update = useUpdateOrganization((profile) => setCustomer(profile))

  useEffect(() => {
    const o = org.data
    if (o) {
      reset({
        legalName: o.legalName, taxId: o.taxId, billingEmail: o.billingEmail ?? '', businessType: o.businessType ?? 'COMPANY',
        line1: o.billingAddress?.line1 ?? '', city: o.billingAddress?.city ?? '', postalCode: o.billingAddress?.postalCode ?? '',
      })
    }
  }, [org.data, reset])

  const billing = org.data?.billingAddress
  const submit = (v) =>
    update.mutate(
      {
        legalName: v.legalName, taxId: v.taxId, billingEmail: v.billingEmail || null, businessType: v.businessType,
        billingAddress: {
          label: billing?.label ?? null, contactName: billing?.contactName ?? null, contactPhone: billing?.contactPhone ?? null,
          line1: v.line1, line2: billing?.line2 ?? null, city: v.city, region: billing?.region ?? null,
          postalCode: v.postalCode || null, countryCode: billing?.countryCode ?? 'MA',
        },
      },
      { onError: (e) => applyServerErrors(e, setError, FIELD_MAP) },
    )

  if (org.isError) return <ErrorState error={org.error} onRetry={org.refetch} />
  if (!org.data) {
    return (
      <div className="space-y-5">
        <Skeleton className="h-40 w-full rounded-2xl" />
        <div className="grid gap-5 lg:grid-cols-[1fr_320px]">
          <Skeleton className="h-96 w-full rounded-2xl" />
          <Skeleton className="h-72 w-full rounded-2xl" />
        </div>
      </div>
    )
  }

  const o = org.data
  const dirty = owner && formState.isDirty
  const address = [billing?.line1, [billing?.postalCode, billing?.city].filter(Boolean).join(' ')].filter(Boolean).join(', ')

  return (
    <>
      <PageHeader title={t('pro.org.title')} subtitle={owner ? t('pro.org.subtitleOwner') : t('pro.org.subtitleMember')} />

      {/* Carte d'identité de l'organisation */}
      <section className="bg-navy-glow relative mb-6 overflow-hidden rounded-2xl p-6 text-white shadow-float sm:p-8">
        <div className="bg-grid-dark pointer-events-none absolute inset-0" aria-hidden />
        <div className="pointer-events-none absolute -end-20 -top-20 size-64 rounded-full bg-brand/25 blur-3xl" aria-hidden />
        <div className="relative flex flex-wrap items-center gap-5">
          <span className="grid size-16 shrink-0 place-items-center rounded-2xl bg-gradient-to-br from-brand-light to-brand-dark text-xl font-extrabold text-white shadow-brand ring-4 ring-white/10 sm:size-20 sm:text-2xl">
            {initials(o.legalName)}
          </span>
          <div className="min-w-0 flex-1">
            <h2 className="truncate text-xl font-extrabold tracking-tight sm:text-2xl">{o.legalName}</h2>
            <div className="mt-2 flex flex-wrap items-center gap-2">
              {o.businessType && <Badge tone="orange" dot={false}><Building2 className="size-3" aria-hidden />{t(`status.businessType.${o.businessType}`)}</Badge>}
              <Badge tone={owner ? 'green' : 'gray'} dot={false}>
                {owner ? <ShieldCheck className="size-3" aria-hidden /> : <Lock className="size-3" aria-hidden />}
                {t(`status.orgRole.${owner ? 'OWNER' : 'MEMBER'}`)}
              </Badge>
            </div>
          </div>
        </div>
        <dl className="relative mt-6 grid gap-3 border-t border-white/10 pt-5 text-[13px] sm:grid-cols-3">
          <HeroMeta icon={FileBadge} label={t('pro.register.taxId')} value={<span className="font-mono" dir="ltr">{o.taxId}</span>} />
          <HeroMeta icon={Mail} label={t('pro.register.billingEmail')} value={o.billingEmail ? <bdi dir="ltr">{o.billingEmail}</bdi> : t('pro.org.notSet')} />
          <HeroMeta icon={MapPin} label={t('pro.register.city')} value={billing?.city || t('pro.org.notSet')} />
        </dl>
      </section>

      <div className="grid items-start gap-6 lg:grid-cols-[1fr_320px]">
        <form noValidate onSubmit={handleSubmit(submit)} className="card overflow-hidden p-0">
          {!owner && (
            <p className="flex items-center gap-2.5 border-b border-amber-200/70 bg-amber-50 px-6 py-3 text-[13px] font-medium text-amber-800">
              <Lock className="size-4 shrink-0" aria-hidden />{t('pro.org.readOnly')}
            </p>
          )}
          <fieldset disabled={!owner} className="divide-y divide-line">
            <FormSection icon={Building2} title={t('pro.org.identity')} hint={t('pro.org.identityHint')}>
              <Field label={t('register.legalName')} error={err('legalName')} className="sm:col-span-2"><input className="input" {...register('legalName')} /></Field>
              <Field label={t('pro.register.taxId')} error={err('taxId')} hint={t('pro.register.taxIdHint')}><input className="input font-mono" dir="ltr" maxLength={15} inputMode="numeric" {...register('taxId')} /></Field>
              <Field label={t('pro.register.businessType')} error={err('businessType')}>
                <select className="input" {...register('businessType')}>
                  {BUSINESS_TYPES.map((b) => <option key={b} value={b}>{t(`status.businessType.${b}`)}</option>)}
                </select>
              </Field>
            </FormSection>
            <FormSection icon={Receipt} title={t('pro.org.billing')} hint={t('pro.org.billingHint')}>
              <Field label={t('pro.register.billingEmail')} error={err('billingEmail')} className="sm:col-span-2"><input type="email" className="input" dir="ltr" {...register('billingEmail')} /></Field>
              <Field label={t('pro.register.address')} error={err('line1')} className="sm:col-span-2"><input className="input" dir="auto" {...register('line1')} /></Field>
              <Field label={t('pro.register.city')} error={err('city')}><input className="input" dir="auto" {...register('city')} /></Field>
              <Field label={t('pro.register.postalCode')} error={err('postalCode')}><input className="input" dir="ltr" {...register('postalCode')} /></Field>
            </FormSection>
          </fieldset>
          <FormError error={update.error} className="mx-6 mb-4" />
          {owner && (
            <footer className="flex flex-wrap items-center justify-between gap-3 border-t border-line bg-slate-50/70 px-6 py-4">
              <p className="flex items-center gap-2 text-[13px] font-medium text-slate-500">
                <span className={dirty ? 'size-2 rounded-full bg-brand' : 'size-2 rounded-full bg-emerald-500'} aria-hidden />
                {dirty ? t('pro.org.dirty') : t('pro.org.upToDate')}
              </p>
              <div className="flex gap-2">
                <Button variant="ghost" disabled={!dirty || update.isPending} onClick={() => reset()}><Undo2 className="size-4" aria-hidden />{t('pro.org.reset')}</Button>
                <Button type="submit" loading={update.isPending} disabled={!dirty}>{t('common.save')}</Button>
              </div>
            </footer>
          )}
        </form>

        <aside className="space-y-5 lg:sticky lg:top-24">
          <section className="card">
            <h3 className="mb-4 text-[15px] font-bold tracking-tight">{t('pro.org.summary')}</h3>
            <dl className="space-y-3.5 text-[13px]">
              <SummaryRow icon={Building2} label={t('pro.register.businessType')} value={o.businessType ? t(`status.businessType.${o.businessType}`) : t('pro.org.notSet')} />
              <SummaryRow icon={FileBadge} label={t('pro.register.taxId')} value={<span className="font-mono" dir="ltr">{o.taxId}</span>} />
              <SummaryRow icon={Mail} label={t('pro.register.billingEmail')} value={o.billingEmail ? <bdi dir="ltr">{o.billingEmail}</bdi> : t('pro.org.notSet')} />
              <SummaryRow icon={MapPin} label={t('pro.register.address')} value={address ? <bdi>{address}</bdi> : t('pro.org.notSet')} />
            </dl>
          </section>
          <section className="rounded-2xl border border-blue-100 bg-gradient-to-br from-blue-50 to-white p-5">
            <h3 className="mb-3 flex items-center gap-2 text-[14px] font-bold text-blue-900"><Info className="size-4 text-blue-600" aria-hidden />{t('pro.org.infoTitle')}</h3>
            <ul className="space-y-2.5 text-[12.5px] text-slate-600">
              {['infoIce', 'infoEmail', 'infoTeam'].map((k) => (
                <li key={k} className="flex gap-2"><span className="mt-1.5 size-1.5 shrink-0 rounded-full bg-blue-400" aria-hidden />{t(`pro.org.${k}`)}</li>
              ))}
            </ul>
          </section>
        </aside>
      </div>
    </>
  )
}

/** Section de formulaire : en-tête (icône, titre, aide) à gauche, champs à droite sur grand écran. */
function FormSection({ icon: Icon, title, hint, children }) {
  return (
    <div className="grid gap-5 p-6 xl:grid-cols-[220px_1fr] xl:gap-8">
      <div className="flex gap-3 xl:flex-col">
        <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-gradient-to-br from-orange-50 to-brand-soft text-brand ring-1 ring-inset ring-orange-200/70">
          <Icon className="size-5" aria-hidden />
        </span>
        <div>
          <h3 className="text-[15px] font-bold tracking-tight">{title}</h3>
          <p className="mt-1 text-[12.5px] text-slate-500">{hint}</p>
        </div>
      </div>
      <div className="grid gap-4 sm:grid-cols-2">{children}</div>
    </div>
  )
}

function HeroMeta({ icon: Icon, label, value }) {
  return (
    <div className="flex min-w-0 items-center gap-3">
      <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-white/10 text-brand-light"><Icon className="size-4" aria-hidden /></span>
      <div className="min-w-0">
        <dt className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">{label}</dt>
        <dd className="truncate font-semibold text-white">{value}</dd>
      </div>
    </div>
  )
}

function SummaryRow({ icon: Icon, label, value }) {
  return (
    <div className="flex gap-3">
      <Icon className="mt-0.5 size-4 shrink-0 text-slate-400" aria-hidden />
      <div className="min-w-0">
        <dt className="text-[11.5px] text-slate-500">{label}</dt>
        <dd className="break-words font-semibold text-ink">{value}</dd>
      </div>
    </div>
  )
}
