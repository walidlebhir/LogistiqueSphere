import { Link, useParams } from 'react-router'
import { useTranslation } from 'react-i18next'
import { Wrench } from 'lucide-react'
import { Button } from '@/components/ui/Button'

/** Écran d'attente pour les modules du menu dont l'API n'est pas encore publiée. */
export default function ComingSoonPage({ titleKey }) {
  const { t } = useTranslation()
  const { tenantId } = useParams()
  return (
    <div className="card mx-auto mt-10 flex max-w-xl flex-col items-center gap-4 py-14 text-center">
      <span className="grid size-14 place-items-center rounded-2xl bg-brand-soft text-brand">
        <Wrench className="size-7" aria-hidden />
      </span>
      <h1 className="text-xl font-extrabold">{t(titleKey)}</h1>
      <p className="font-semibold">{t('common.comingSoonTitle')}</p>
      <p className="max-w-md text-slate-500">{t('common.comingSoonText')}</p>
      <Link to={`/t/${tenantId}/dashboard`}>
        <Button variant="outline">{t('common.backToDashboard')}</Button>
      </Link>
    </div>
  )
}
