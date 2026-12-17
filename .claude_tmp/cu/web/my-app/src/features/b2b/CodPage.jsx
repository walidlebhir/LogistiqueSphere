import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Wallet } from 'lucide-react'
import { PageHeader } from '@/components/ui/PageHeader'
import { Card } from '@/components/ui/Card'
import { Table } from '@/components/ui/Table'
import { KpiCard } from '@/components/ui/KpiCard'
import { StatusBadge } from '@/components/ui/StatusBadge'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { formatDate, formatMoney } from '@/lib/format'
import { useCod } from './api'
import { PeriodFilter } from './PeriodFilter'
import { defaultPeriod } from './period'

/**
 * Suivi des montants contre-remboursement (US-B2B-08) : chaque expédition avec COD, son montant et son état
 * (à collecter, collecté, reversé). Totaux par devise : jamais d'addition de devises différentes (RG-TR-30).
 */
export default function CodPage() {
  const { t } = useTranslation()
  const [period, setPeriod] = useState(defaultPeriod)
  const cod = useCod(period)
  const totals = useMemo(() => {
    const byKey = {}
    for (const l of (cod.data ?? []).filter((x) => x.requestStatus !== 'CANCELLED')) {
      const k = `${l.codStatus}|${l.currency}`
      byKey[k] = (byKey[k] ?? 0) + Number(l.amount)
    }
    return byKey
  }, [cod.data])
  const sum = (status) =>
    Object.entries(totals).filter(([k]) => k.startsWith(`${status}|`)).map(([k, v]) => formatMoney(v, k.split('|')[1])).join(' · ') || formatMoney(0)

  return (
    <>
      <PageHeader title={t('pro.cod.title')} subtitle={t('pro.cod.subtitle')} />
      <div className="mb-5"><PeriodFilter value={period} onChange={setPeriod} /></div>
      <div className="mb-5 grid gap-4 sm:grid-cols-3">
        {['TO_COLLECT', 'COLLECTED', 'REMITTED'].map((s, i) => (
          <KpiCard key={s} compact label={t(`status.cod.${s}`)} value={sum(s)} icon={Wallet} tone={['amber', 'blue', 'green'][i]} />
        ))}
      </div>
      <Card>
        {cod.isPending ? (
          <TableSkeleton />
        ) : cod.isError ? (
          <ErrorState error={cod.error} onRetry={cod.refetch} />
        ) : cod.data.length === 0 ? (
          <EmptyState message={t('pro.cod.empty')} />
        ) : (
          <Table minWidth={820} columns={[{ label: t('pro.shipments.colRef') }, { label: t('pro.shipments.colRecipient') }, { label: t('pro.cod.amount'), end: true }, { label: t('pro.cod.shipment') }, { label: t('pro.cod.state') }]}>
            {cod.data.map((l) => (
              <tr key={l.shipmentRequestId}>
                <td><p className="font-mono text-[12.5px] font-semibold" dir="ltr">{l.orderReference}</p><p className="text-xs text-slate-500">{formatDate(l.createdAt)}</p></td>
                <td>{l.recipientName}<p className="text-xs text-slate-500">{l.city}</p></td>
                <td className="text-end font-semibold">{formatMoney(l.amount, l.currency)}</td>
                <td><StatusBadge domain="shipmentRequest" value={l.requestStatus} /></td>
                <td><StatusBadge domain="cod" value={l.codStatus} />{l.remittedAt && <p className="mt-1 text-xs text-slate-500">{formatDate(l.remittedAt)}</p>}</td>
              </tr>
            ))}
          </Table>
        )}
        <p className="mt-4 text-xs text-slate-400">{t('pro.cod.note')}</p>
      </Card>
    </>
  )
}
