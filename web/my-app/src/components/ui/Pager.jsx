import { useTranslation } from 'react-i18next'
import { Button } from './Button'

/** Pagination simple (Page<T> du backend). */
export function Pager({ page, totalPages, total, onChange }) {
  const { t } = useTranslation()
  if (!totalPages || totalPages <= 1) return null
  return (
    <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-line pt-4 text-[13px] text-slate-500">
      <span>{t('common.pageOf', { page: page + 1, pages: totalPages, total })}</span>
      <div className="flex gap-2">
        <Button size="sm" variant="outline" disabled={page <= 0} onClick={() => onChange(page - 1)}>{t('common.previous')}</Button>
        <Button size="sm" variant="outline" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>{t('common.next')}</Button>
      </div>
    </div>
  )
}
