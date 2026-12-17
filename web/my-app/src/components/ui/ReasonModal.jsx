import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Modal } from './Modal'
import { Button } from './Button'
import { Field } from './Field'
import { FormError } from './FormError'

/**
 * Demande un motif / une note avant une action (annulation, mise hors service, refus, résolution…).
 * `options` : liste de motifs normalisés (select) ; sinon zone de texte libre.
 */
export function ReasonModal({ open, title, label, confirmLabel, required = true, options, optionLabel, onClose, onConfirm, loading, error, tone = 'danger' }) {
  const { t } = useTranslation()
  return (
    <Modal open={open} onClose={onClose} title={title} variant="dialog">
      {open && (
        <ReasonForm
          label={label}
          confirmLabel={confirmLabel ?? t('common.confirm')}
          required={required}
          options={options}
          optionLabel={optionLabel}
          onClose={onClose}
          onConfirm={onConfirm}
          loading={loading}
          error={error}
          tone={tone}
        />
      )}
    </Modal>
  )
}

function ReasonForm({ label, confirmLabel, required, options, optionLabel, onClose, onConfirm, loading, error, tone }) {
  const { t } = useTranslation()
  const [value, setValue] = useState(options?.[0] ?? '')
  const invalid = required && !String(value).trim()
  return (
    <form
      className="space-y-4"
      onSubmit={(e) => {
        e.preventDefault()
        if (!invalid) onConfirm(value.trim())
      }}
    >
      <Field label={label}>
        {options ? (
          <select className="input" value={value} onChange={(e) => setValue(e.target.value)}>
            {options.map((o) => <option key={o} value={o}>{optionLabel ? optionLabel(o) : o}</option>)}
          </select>
        ) : (
          <textarea className="input min-h-24" maxLength={500} value={value} onChange={(e) => setValue(e.target.value)} required={required} />
        )}
      </Field>
      <FormError error={error} />
      <div className="-mx-6 -mb-5 flex justify-end gap-2 border-t border-line px-6 py-4">
        <Button variant="outline" onClick={onClose}>{t('common.cancel')}</Button>
        <Button type="submit" variant={tone} loading={loading} disabled={invalid}>{confirmLabel}</Button>
      </div>
    </form>
  )
}
