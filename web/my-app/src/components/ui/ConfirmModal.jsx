import { useTranslation } from 'react-i18next'
import { Modal } from './Modal'
import { Button } from './Button'
import { FormError } from './FormError'

/** Confirmation d'une action sensible (fermeture d'un site, désactivation d'un compte…), avec l'erreur serveur éventuelle. */
export function ConfirmModal({ open, title, message, confirmLabel, onClose, onConfirm, loading, error, tone = 'danger' }) {
  const { t } = useTranslation()
  return (
    <Modal
      variant="dialog"
      open={open}
      onClose={onClose}
      title={title}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
          <Button variant={tone} loading={loading} onClick={onConfirm}>{confirmLabel ?? t('common.confirm')}</Button>
        </>
      }
    >
      <p className="text-[13.5px] text-slate-600">{message}</p>
      <FormError error={error} className="mt-4" />
    </Modal>
  )
}
