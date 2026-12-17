import { useTranslation } from 'react-i18next'
import { formatMoney, formatNumber } from '@/lib/format'

/**
 * Détail d'un prix (QuoteBreakdown du module pricing) : poids taxable, lignes (base, surcharges, options, TVA)
 * et total TTC. Partagé par le simulateur du transporteur et le comparateur d'offres du client.
 */
export function PriceBreakdown({ price, compact = false }) {
  const { t } = useTranslation()
  if (!price) return null
  return (
    <div className="text-[13px]">
      {!compact && (
        <p className="mb-2 text-xs text-slate-500">
          {t('price.weights', {
            real: formatNumber(price.realWeightKg), volumetric: formatNumber(price.volumetricWeightKg), chargeable: formatNumber(price.chargeableWeightKg),
          })}
        </p>
      )}
      <dl className="space-y-1">
        {price.lines.map((l) => (
          <div key={`${l.category}-${l.code}`} className="flex justify-between gap-4">
            <dt className="text-slate-600">{t(`price.line.${l.code}`, { rate: formatNumber(price.vatRate * 100) })}</dt>
            <dd className="tabular-nums" dir="ltr">{formatMoney(l.amount, price.currency)}</dd>
          </div>
        ))}
        <div className="flex justify-between gap-4 border-t border-line pt-1.5 font-bold">
          <dt>{t('price.total')}</dt>
          <dd className="tabular-nums" dir="ltr">{formatMoney(price.total, price.currency)}</dd>
        </div>
      </dl>
    </div>
  )
}
