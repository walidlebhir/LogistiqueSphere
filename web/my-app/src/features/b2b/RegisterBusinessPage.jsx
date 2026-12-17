import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Link } from 'react-router'
import { useTranslation } from 'react-i18next'
import { Briefcase, CircleCheck } from 'lucide-react'
import { Button } from '@/components/ui/Button'
import { Field } from '@/components/ui/Field'
import { FormError } from '@/components/ui/FormError'
import { customerApi } from '@/api/endpoints'
import { applyServerErrors } from '@/lib/formErrors'
import { useFieldError } from '@/lib/useFieldError'
import { AuthShell } from '@/features/auth/AuthShell'
import { BUSINESS_TYPES } from './api'

/**
 * RegisterBusinessRequest (POST /api/v1/customers/register/business) : compte du propriétaire,
 * raison sociale, ICE (15 chiffres au Maroc), e-mail et adresse de facturation, type d'activité.
 */
const schema = z
  .object({
    businessType: z.enum(BUSINESS_TYPES),
    legalName: z.string().trim().min(2, 'validation.required').max(200),
    taxId: z.string().trim().regex(/^\d{15}$/, 'validation.ice'),
    billingEmail: z.union([z.literal(''), z.email('validation.email').max(255)]),
    line1: z.string().trim().min(1, 'validation.required').max(255),
    city: z.string().trim().min(1, 'validation.required').max(100),
    postalCode: z.string().trim().max(20).optional(),
    firstName: z.string().trim().min(1, 'validation.required').max(100),
    lastName: z.string().trim().min(1, 'validation.required').max(100),
    email: z.email('validation.email').max(255),
    phone: z.string().trim().max(30).optional(),
    password: z.string().min(10, 'validation.password').max(72),
    confirm: z.string(),
    marketingConsent: z.boolean().optional(),
    terms: z.literal(true, { error: 'validation.terms' }),
  })
  .refine((v) => v.password === v.confirm, { path: ['confirm'], message: 'validation.passwordMatch' })

/** Erreurs serveur imbriquées (owner.email, billingAddress.line1…) → champs plats du formulaire. */
const FIELD_MAP = {
  'owner.email': 'email', 'owner.password': 'password', 'owner.firstName': 'firstName', 'owner.lastName': 'lastName',
  'owner.phone': 'phone', 'billingAddress.line1': 'line1', 'billingAddress.city': 'city', 'billingAddress.postalCode': 'postalCode',
}

/**
 * Inscription d'un client professionnel (US-B2B-01) : entreprise, e-commerçant, agent import/export,
 * transitaire, industriel… Parcours SÉPARÉ de l'inscription transporteur : il crée un compte client
 * (propriétaire OWNER) et son organisation, sans tenant transporteur. Connexion directe ensuite.
 */
export default function RegisterBusinessPage() {
  const { t, i18n } = useTranslation()
  const [done, setDone] = useState(false)
  const [serverError, setServerError] = useState(null)
  const { register, handleSubmit, setError, formState } = useForm({
    resolver: zodResolver(schema),
    defaultValues: { businessType: 'COMPANY', billingEmail: '', marketingConsent: false, terms: false },
  })
  const err = useFieldError(formState)

  const onSubmit = async (v) => {
    setServerError(null)
    try {
      await customerApi.registerBusiness({
        owner: { email: v.email, password: v.password, firstName: v.firstName, lastName: v.lastName, phone: v.phone || null, locale: i18n.language },
        legalName: v.legalName,
        taxId: v.taxId,
        billingEmail: v.billingEmail || null,
        billingAddress: { line1: v.line1, city: v.city, postalCode: v.postalCode || null, countryCode: 'MA', contactName: `${v.firstName} ${v.lastName}`, contactPhone: v.phone || null },
        marketingConsent: !!v.marketingConsent,
        businessType: v.businessType,
      })
      setDone(true)
    } catch (e) {
      if (!applyServerErrors(e, setError, FIELD_MAP)) setServerError(e)
    }
  }

  if (done) {
    return (
      <AuthShell icon={CircleCheck} title={t('pro.register.doneTitle')} subtitle={t('pro.register.doneText')}>
        <Link to="/login"><Button className="w-full">{t('auth.submit')}</Button></Link>
      </AuthShell>
    )
  }

  return (
    <AuthShell icon={Briefcase} title={t('pro.register.title')} subtitle={t('pro.register.subtitle')} wide>
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="grid gap-4 sm:grid-cols-2">
        <p className="text-xs font-bold uppercase tracking-wide text-slate-400 sm:col-span-2">{t('pro.register.company')}</p>
        <Field label={t('pro.register.businessType')} error={err('businessType')} className="sm:col-span-2">
          <select className="input" {...register('businessType')}>
            {BUSINESS_TYPES.map((b) => <option key={b} value={b}>{t(`status.businessType.${b}`)}</option>)}
          </select>
        </Field>
        <Field label={t('register.legalName')} error={err('legalName')} className="sm:col-span-2">
          <input className="input" autoComplete="organization" {...register('legalName')} />
        </Field>
        <Field label={t('pro.register.taxId')} error={err('taxId')} hint={t('pro.register.taxIdHint')}>
          <input className="input" dir="ltr" inputMode="numeric" maxLength={15} {...register('taxId')} />
        </Field>
        <Field label={t('pro.register.billingEmail')} error={err('billingEmail')}>
          <input type="email" className="input" dir="ltr" {...register('billingEmail')} />
        </Field>
        <Field label={t('pro.register.address')} error={err('line1')} className="sm:col-span-2">
          <input className="input" autoComplete="street-address" {...register('line1')} />
        </Field>
        <Field label={t('pro.register.city')} error={err('city')}>
          <input className="input" autoComplete="address-level2" {...register('city')} />
        </Field>
        <Field label={t('pro.register.postalCode')} error={err('postalCode')}>
          <input className="input" dir="ltr" autoComplete="postal-code" {...register('postalCode')} />
        </Field>

        <p className="mt-2 text-xs font-bold uppercase tracking-wide text-slate-400 sm:col-span-2">{t('pro.register.owner')}</p>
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

        <label className="flex items-start gap-2 text-sm text-slate-600 sm:col-span-2">
          <input type="checkbox" className="mt-1" {...register('terms')} />
          <span>{t('pro.register.terms')}{err('terms') && <span className="block text-xs text-red-600">{err('terms')}</span>}</span>
        </label>
        <label className="flex items-start gap-2 text-sm text-slate-600 sm:col-span-2">
          <input type="checkbox" className="mt-1" {...register('marketingConsent')} />
          <span>{t('pro.register.marketing')}</span>
        </label>
        <FormError error={serverError} className="sm:col-span-2" />
        <Button type="submit" className="sm:col-span-2" loading={formState.isSubmitting}>{t('pro.register.submit')}</Button>
      </form>
      <p className="mt-6 text-center text-sm text-slate-500">
        {t('register.haveAccount')} <Link to="/login" className="font-semibold text-brand">{t('auth.submit')}</Link>
      </p>
      <p className="mt-2 text-center text-sm text-slate-500">
        {t('pro.register.carrierInstead')} <Link to="/inscription" className="font-semibold text-brand">{t('auth.registerLink')}</Link>
      </p>
    </AuthShell>
  )
}
