import { useTranslation } from 'react-i18next'
import { Badge } from './Badge'

/**
 * Affiche un statut métier traduit (jamais la valeur brute de l'enum, skill i18n-rtl).
 * La couleur dépend du domaine et de la valeur.
 */
const TONE_BY_DOMAIN = {
  vehicle: { AVAILABLE: 'green', IN_USE: 'blue', MAINTENANCE: 'amber', OUT_OF_SERVICE: 'red' },
  availability: { AVAILABLE: 'green', ON_MISSION: 'blue', OFF_DUTY: 'gray' },
  mission: { PICKUP: 'blue', TRANSFER: 'violet', DELIVERY: 'orange', RETURN: 'red' },
  shipment: { CREATED: 'gray', READY_FOR_PICKUP: 'blue', PICKED_UP: 'blue', IN_TRANSIT: 'blue', OUT_FOR_DELIVERY: 'orange', DELIVERED: 'green', CUSTOMS_HOLD: 'amber', DELIVERY_FAILED: 'red', RETURNING: 'amber', RETURNED: 'gray', LOST: 'red', CANCELLED: 'gray' },
  missionStatus: { PLANNED: 'gray', ASSIGNED: 'blue', IN_PROGRESS: 'orange', COMPLETED: 'green', FAILED: 'red', CANCELLED: 'gray' },
  employee: { INVITED: 'amber', ACTIVE: 'green', DISABLED: 'gray' },
  site: { ACTIVE: 'green', CLOSED: 'gray' },
  incident: { ABSENT: 'amber', DAMAGE: 'red', BREAKDOWN: 'red', LOSS: 'red', REFUSAL: 'amber', DELAY: 'amber', ACCIDENT: 'red' },
  incidentStatus: { OPEN: 'red', ESCALATED: 'orange', RESOLVED: 'green' },
  assignment: { PROPOSED: 'amber', ACCEPTED: 'green', DECLINED: 'red', REVOKED: 'gray' },
  marketplace: { HIDDEN: 'gray', PENDING_VALIDATION: 'amber', PUBLISHED: 'green', BLOCKED: 'red' },
  tenant: { UNDER_REVIEW: 'amber', ACTIVE: 'green', REJECTED: 'red', SUSPENDED: 'red', CLOSED: 'gray' },
  subscription: { TRIAL: 'blue', ACTIVE: 'green', PAST_DUE: 'red', SUSPENDED: 'red', CANCELLED: 'gray' },
  // Espace client professionnel (B2B)
  shipmentRequest: { READY: 'blue', BOOKED: 'green', CANCELLED: 'gray' },
  importBatch: { VALIDATED: 'green', PARTIALLY_VALIDATED: 'amber', REJECTED: 'red' },
  cod: { TO_COLLECT: 'amber', COLLECTED: 'blue', REMITTED: 'green' },
  apiKey: { ACTIVE: 'green', EXPIRED: 'amber', REVOKED: 'gray' },
  orgMembership: { ACTIVE: 'green', INVITED: 'amber', REMOVED: 'gray' },
  // Offres, grilles tarifaires et réservations
  offer: { DRAFT: 'gray', PENDING_VALIDATION: 'amber', PUBLISHED: 'green', SUSPENDED: 'red' },
  rateCard: { ACTIVE: 'green', SCHEDULED: 'blue', EXPIRED: 'gray' },
  booking: { DRAFT: 'gray', QUOTED: 'gray', PENDING_PAYMENT: 'amber', PENDING_ACCEPTANCE: 'amber', CONFIRMED: 'green', REJECTED: 'red', CANCELLED: 'gray' },
}

export function StatusBadge({ domain, value, className }) {
  const { t } = useTranslation()
  return (
    <Badge tone={TONE_BY_DOMAIN[domain]?.[value] ?? 'gray'} className={className}>
      {t(`status.${domain}.${value}`)}
    </Badge>
  )
}
