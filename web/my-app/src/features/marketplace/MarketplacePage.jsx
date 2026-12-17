import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useFieldArray, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { ExternalLink, EyeOff, MapPin, Plus, Send, Star, Trash2 } from 'lucide-react'
import { Link } from 'react-router'
import { PageHeader } from '@/components/ui/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { Modal } from '@/components/ui/Modal'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { formatNumber } from '@/lib/format'
import { useTenant } from '@/lib/useTenant'
import { useCreateZone, useDeleteZone, useProfile, useProfileVisibility, useUpdateProfile, useZones } from './api'

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']

const profileSchema = z.object({
  displayName: z.string().trim().min(1, 'validation.required').max(200),
  description: z.string().max(5000).optional(),
  logoUrl: z.union([z.literal(''), z.string().regex(/^https:\/\/.+/, 'validation.https')]).optional(),
  publicEmail: z.union([z.literal(''), z.email('validation.email')]).optional(),
  publicPhone: z.string().max(30).optional(),
  terms: z.string().max(20000).optional(),
  openingHours: z
    .array(z.object({ day: z.enum(DAYS), opens: z.string().min(1, 'validation.required'), closes: z.string().min(1, 'validation.required') }))
    .max(21)
    .refine((slots) => slots.every((s) => s.closes > s.opens), { message: 'validation.hours' }),
})

const zoneSchema = z.object({
  name: z.string().trim().min(1, 'validation.required').max(120),
  countryCode: z.string().trim().toUpperCase().regex(/^[A-Z]{2}$/, 'validation.country'),
  region: z.string().optional(),
  city: z.string().optional(),
  postalCodes: z.string().optional(),
  excluded: z.boolean().default(false),
})

/**
 * Vitrine marketplace (spec 03 commercial) : profil public, publication et zones de couverture.
 * Édition du profil : SALES (+ ADMIN) — toute modification d'un profil publié repasse en validation ;
 * soumission / masquage et zones : ADMIN. Les autres rôles consultent.
 */
export default function MarketplacePage() {
  const { t } = useTranslation()
  const { tenantId, can } = useTenant()
  const profile = useProfile(tenantId)
  const visibility = useProfileVisibility(tenantId)
  const status = profile.data?.marketplaceStatus

  return (
    <>
      <PageHeader
        title={t('marketplace.title')}
        subtitle={t('marketplace.subtitle')}
        actions={
          profile.data && (
            <>
              {/* Aperçu de la fiche telle que la voient les clients (visible seulement une fois publiée, RG-VIS-01). */}
              {status === 'PUBLISHED' && (
                <Link to={`/marketplace/${profile.data.id}`} target="_blank" rel="noopener">
                  <Button variant="outline"><ExternalLink className="size-4" aria-hidden />{t('marketplace.viewPublic')}</Button>
                </Link>
              )}
              {can('profile.publish') && status === 'HIDDEN' && (
                <Button loading={visibility.isPending} onClick={() => visibility.mutate('submit')}><Send className="size-4" aria-hidden />{t('marketplace.submit')}</Button>
              )}
              {can('profile.publish') && status !== 'HIDDEN' && status !== 'BLOCKED' && (
                <Button variant="outline" loading={visibility.isPending} onClick={() => visibility.mutate('hide')}><EyeOff className="size-4" aria-hidden />{t('marketplace.hide')}</Button>
              )}
            </>
          )
        }
      />
      <div className="grid gap-5 xl:grid-cols-[1fr_380px]">
        <Card
          title={t('marketplace.profile')}
          action={status && <StatusBadge domain="marketplace" value={status} />}
        >
          {profile.isPending ? <Skeleton className="h-96" /> : profile.isError ? <ErrorState error={profile.error} onRetry={profile.refetch} /> : (
            <ProfileForm profile={profile.data} tenantId={tenantId} readOnly={!can('profile.write')} />
          )}
        </Card>
        <div className="space-y-5">
          {profile.data && (
            <Card title={t('marketplace.reputation')}>
              <p className="flex items-center gap-2 text-2xl font-extrabold">
                <Star className="size-6 fill-amber-400 text-amber-400" aria-hidden />
                <bdi>{profile.data.ratingAvg != null ? formatNumber(profile.data.ratingAvg, { maximumFractionDigits: 1 }) : '—'}</bdi>
                <span className="text-sm font-medium text-slate-500">{t('marketplace.reviews', { count: profile.data.ratingCount ?? 0 })}</span>
              </p>
              <p className="mt-2 text-xs text-slate-500">{t(`marketplace.statusHint.${status}`, { defaultValue: '' })}</p>
            </Card>
          )}
          <Zones tenantId={tenantId} writable={can('zones.write')} />
        </div>
      </div>
    </>
  )
}

function ProfileForm({ profile, tenantId, readOnly }) {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState, control } = useForm({ resolver: zodResolver(profileSchema) })
  const hours = useFieldArray({ control, name: 'openingHours' })
  const err = useFieldError(formState)
  const save = useUpdateProfile(tenantId)

  useEffect(() => {
    const v = (x) => x ?? ''
    reset({
      displayName: v(profile.displayName), description: v(profile.description), logoUrl: v(profile.logoUrl),
      publicEmail: v(profile.publicEmail), publicPhone: v(profile.publicPhone), terms: v(profile.terms),
      openingHours: (profile.openingHours ?? []).map((h) => ({ day: h.day, opens: h.opens?.slice(0, 5), closes: h.closes?.slice(0, 5) })),
    })
  }, [profile, reset])

  const onSubmit = (v) => {
    const blank = (x) => (x === '' ? null : x)
    save.mutate(
      { ...v, description: blank(v.description), logoUrl: blank(v.logoUrl), publicEmail: blank(v.publicEmail), publicPhone: blank(v.publicPhone), terms: blank(v.terms) },
      { onError: (e) => applyServerErrors(e, setError) },
    )
  }

  return (
    <form noValidate onSubmit={handleSubmit(onSubmit)}>
      <fieldset disabled={readOnly} className="grid gap-4 sm:grid-cols-2">
        <Field label={t('marketplace.displayName')} error={err('displayName')}>
          <input className="input" {...register('displayName')} />
        </Field>
        <Field label={t('marketplace.legalName')}>
          <input className="input" value={profile.legalName ?? ''} disabled readOnly />
        </Field>
        <Field label={t('marketplace.description')} error={err('description')} className="sm:col-span-2">
          <textarea className="input min-h-24" {...register('description')} />
        </Field>
        <Field label={t('marketplace.publicEmail')} error={err('publicEmail')}>
          <input type="email" className="input" dir="ltr" {...register('publicEmail')} />
        </Field>
        <Field label={t('marketplace.publicPhone')} error={err('publicPhone')}>
          <input className="input" dir="ltr" {...register('publicPhone')} />
        </Field>
        <Field label={t('marketplace.logoUrl')} error={err('logoUrl')} className="sm:col-span-2">
          <input className="input" dir="ltr" placeholder="https://" {...register('logoUrl')} />
        </Field>
        <div className="sm:col-span-2">
          <p className="label">{t('marketplace.openingHours')}</p>
          <ul className="space-y-2">
            {hours.fields.map((f, i) => (
              <li key={f.id} className="flex flex-wrap items-center gap-2">
                <select className="input w-40" {...register(`openingHours.${i}.day`)} aria-label={t('marketplace.day')}>
                  {DAYS.map((d) => <option key={d} value={d}>{t(`days.${d}`)}</option>)}
                </select>
                <input type="time" className="input w-32" {...register(`openingHours.${i}.opens`)} aria-label={t('marketplace.opens')} />
                <span aria-hidden>–</span>
                <input type="time" className="input w-32" {...register(`openingHours.${i}.closes`)} aria-label={t('marketplace.closes')} />
                {!readOnly && (
                  <Button size="sm" variant="ghost" onClick={() => hours.remove(i)} aria-label={t('common.delete')}><Trash2 className="size-4" aria-hidden /></Button>
                )}
              </li>
            ))}
          </ul>
          {err('openingHours') && <p className="mt-1 text-xs font-medium text-red-600" role="alert">{err('openingHours')}</p>}
          {!readOnly && hours.fields.length < 21 && (
            <Button size="sm" variant="outline" className="mt-2" onClick={() => hours.append({ day: 'MONDAY', opens: '08:00', closes: '18:00' })}>
              <Plus className="size-3.5" aria-hidden />{t('marketplace.addSlot')}
            </Button>
          )}
        </div>
        <Field label={t('marketplace.terms')} error={err('terms')} className="sm:col-span-2">
          <textarea className="input min-h-20" {...register('terms')} />
        </Field>
      </fieldset>
      <FormError error={save.error} className="mt-4" />
      {readOnly ? (
        <p className="mt-4 text-xs text-slate-500">{t('marketplace.readOnly')}</p>
      ) : (
        <div className="mt-5 flex items-center justify-between gap-3 border-t border-line pt-4">
          <p className="text-xs text-slate-500">{t('marketplace.revalidationHint')}</p>
          <Button type="submit" loading={save.isPending}>{t('common.save')}</Button>
        </div>
      )}
    </form>
  )
}

function Zones({ tenantId, writable }) {
  const { t } = useTranslation()
  const zones = useZones(tenantId)
  const remove = useDeleteZone(tenantId)
  const [adding, setAdding] = useState(false)
  return (
    <Card
      title={t('zones.title')}
      action={writable && <Button size="sm" variant="outline" onClick={() => setAdding(true)}><Plus className="size-3.5" aria-hidden />{t('zones.add')}</Button>}
    >
      {zones.isPending ? <Skeleton className="h-24" /> : zones.isError ? <ErrorState error={zones.error} onRetry={zones.refetch} /> : zones.data.length === 0 ? (
        <EmptyState message={t('zones.empty')} />
      ) : (
        <ul className="divide-y divide-line">
          {zones.data.map((z) => (
            <li key={z.id} className="flex items-start gap-3 py-3">
              <MapPin className={`mt-0.5 size-4 shrink-0 ${z.excluded ? 'text-red-500' : 'text-brand'}`} aria-hidden />
              <div className="min-w-0 flex-1 text-[13px]">
                <p className="font-semibold">{z.name} {z.excluded && <Badge tone="red" dot={false}>{t('zones.excluded')}</Badge>}</p>
                <p className="text-xs text-slate-500">{[z.city, z.region, z.countryCode].filter(Boolean).join(' · ')}</p>
                {z.postalCodes?.length > 0 && <p className="text-xs text-slate-500" dir="ltr">{z.postalCodes.join(', ')}</p>}
              </div>
              {writable && (
                <Button size="sm" variant="ghost" aria-label={t('common.delete')} disabled={remove.isPending} onClick={() => remove.mutate(z)}>
                  <Trash2 className="size-4 text-red-600" aria-hidden />
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}
      {writable && <ZoneModal open={adding} tenantId={tenantId} onClose={() => setAdding(false)} />}
    </Card>
  )
}

function ZoneModal({ open, tenantId, onClose }) {
  const { t } = useTranslation()
  const { register, handleSubmit, reset, setError, formState } = useForm({ resolver: zodResolver(zoneSchema) })
  const err = useFieldError(formState)
  const create = useCreateZone(tenantId, onClose)

  useEffect(() => {
    if (open) {
      reset({ name: '', countryCode: 'MA', region: '', city: '', postalCodes: '', excluded: false })
      create.reset()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  const onSubmit = (v) =>
    create.mutate(
      {
        name: v.name,
        countryCode: v.countryCode,
        region: v.region || null,
        city: v.city || null,
        postalCodes: (v.postalCodes ?? '').split(/[\s,;]+/).filter(Boolean),
        excluded: v.excluded,
      },
      { onError: (e) => applyServerErrors(e, setError) },
    )

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={t('zones.add')}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button type="submit" form="zone-form" loading={create.isPending}>{t('common.save')}</Button>
        </>
      }
    >
      <form id="zone-form" noValidate onSubmit={handleSubmit(onSubmit)} className="grid gap-4 sm:grid-cols-2">
        <Field label={t('zones.name')} error={err('name')} className="sm:col-span-2"><input className="input" {...register('name')} /></Field>
        <Field label={t('zones.country')} error={err('countryCode')}><input className="input uppercase" maxLength={2} dir="ltr" {...register('countryCode')} /></Field>
        <Field label={t('zones.region')} error={err('region')}><input className="input" {...register('region')} /></Field>
        <Field label={t('zones.city')} error={err('city')}><input className="input" {...register('city')} /></Field>
        <Field label={t('zones.postalCodes')} hint={t('zones.postalCodesHint')} error={err('postalCodes')}><input className="input" dir="ltr" {...register('postalCodes')} /></Field>
        <label className="flex items-center gap-2 text-sm sm:col-span-2">
          <input type="checkbox" className="size-4 accent-brand" {...register('excluded')} />{t('zones.excludedHint')}
        </label>
        <FormError error={create.error} className="sm:col-span-2" />
      </form>
    </Modal>
  )
}
