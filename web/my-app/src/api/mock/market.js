/**
 * Données partagées de la marketplace simulée : offres de tous les transporteurs (modules marketplace et pricing),
 * grilles tarifaires et réservations (module booking). Créées une seule fois, lues par catalogRoutes.js
 * (fiches publiques) et bookingRoutes.js (offres du transporteur, devis, réservations).
 *
 * Le calcul de prix est un portage de QuoteCalculator (backend) : poids taxable = max(réel, volumétrique),
 * grille la plus spécifique (zone de départ et d'arrivée) puis la plus récente, minimum de perception,
 * surcharges (carburant, zone éloignée, fragile, samedi), assurance, TVA 20 %.
 */
export const VAT_RATE = 0.2
const DAY = 86_400_000

/** Minuscules, sans accents ni espaces superflus (comme QuoteCalculator.normalize). */
export const norm = (v) => String(v ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim().replace(/\s+/g, ' ')
const round2 = (n) => Math.round((n + Number.EPSILON) * 100) / 100
const isoDay = (offsetDays = 0) => new Date(Date.now() + offsetDays * DAY).toLocaleDateString('sv-SE')

/** Champs ajoutés par la migration V35 (conditions de réservation de l'offre). */
const terms = (o, tenantId, carrierId, extra = {}) => ({
  ...o, tenantId, carrierId, transportMode: o.transportMode ?? 'ROAD', scope: o.scope ?? 'NATIONAL', currency: 'MAD',
  codMaxAmount: o.codAllowed ? 5000 : null, acceptanceMode: 'MANUAL', responseSlaHours: 24, rejectionReason: null,
  updatedAt: new Date(Date.now() - 20 * DAY).toISOString(), version: 0, ...extra,
})

/** Grille nationale (sans zone) : la plus générale. */
const card = (serviceOfferId, tenantId, weightFromKg, weightToKg, basePrice, pricePerKg, minimumPrice, surcharges = {}, extra = {}) => ({
  id: crypto.randomUUID(), tenantId, serviceOfferId, originZoneId: null, destinationZoneId: null, weightFromKg, weightToKg, currency: 'MAD',
  basePrice, pricePerKg, minimumPrice, volumetricDivisor: 5000,
  surcharges: { fuelPercent: 8, remoteAreaAmount: null, fragileAmount: 15, saturdayAmount: 20, insurancePercent: 1, ...surcharges },
  validFrom: isoDay(-60), validTo: null, ...extra,
})

/**
 * @param db base simulée (Atlas Express = espace transporteur connecté : db.profile, db.zones)
 * @param others autres transporteurs de la marketplace (catalogRoutes.js), dont les offres sont reprises ici
 */
export function initMarket(db, others) {
  if (db.market) return db.market
  const atlasTenant = db.profile.tenantId
  const atlasOffers = [
    terms({ id: 'of-atlas-1', name: 'Express 24 h', serviceType: 'EXPRESS', maxWeightKg: 30, maxLengthCm: 120, homePickup: true, relayDropoff: false,
      codAllowed: false, estimatedDaysMin: 1, estimatedDaysMax: 1, status: 'PUBLISHED' }, atlasTenant, db.profile.id),
    terms({ id: 'of-atlas-2', name: 'Standard relais', serviceType: 'RELAY', maxWeightKg: 20, maxLengthCm: 100, homePickup: false, relayDropoff: true,
      codAllowed: true, estimatedDaysMin: 2, estimatedDaysMax: 3, status: 'PUBLISHED' }, atlasTenant, db.profile.id, { acceptanceMode: 'AUTO' }),
    terms({ id: 'of-atlas-3', name: 'Fret national', serviceType: 'FREIGHT', maxWeightKg: 2000, maxLengthCm: null, homePickup: true, relayDropoff: false,
      codAllowed: false, estimatedDaysMin: 2, estimatedDaysMax: 4, status: 'DRAFT' }, atlasTenant, db.profile.id, { responseSlaHours: 48 }),
  ]
  // Les autres transporteurs : identifiant du profil = identifiant du tenant (simplification du mode simulé).
  for (const c of others) c.zones = c.zones.map((z, i) => ({ id: z.id ?? `${c.id}-z${i}`, postalCodes: [], ...z }))
  const otherOffers = others.flatMap((c) => c.offers.map((o) => terms(o, c.id, c.id)))
  const offers = [...atlasOffers, ...otherOffers]

  const rateCards = [
    card('of-atlas-1', atlasTenant, 0, 5, 35, 6, 40),
    card('of-atlas-1', atlasTenant, 5, 30, 45, 5, null),
    card('of-atlas-2', atlasTenant, 0, 20, 22, 3.5, 25, { fuelPercent: 5 }),
    // Hausse annoncée (US-COM-06) : en vigueur dans 15 jours.
    card('of-atlas-2', atlasTenant, 0, 20, 24, 3.8, 27, { fuelPercent: 5 }, { validFrom: isoDay(15) }),
    ...otherOffers.map((o) => (o.serviceType === 'FREIGHT'
      ? card(o.id, o.tenantId, 0, null, 300, 1.2, 350, { fragileAmount: 50 })
      : o.serviceType === 'SPECIALIZED'
        ? card(o.id, o.tenantId, 0, null, 80, 3, 90, { saturdayAmount: 40 })
        : card(o.id, o.tenantId, 0, null, 30, 5, 35))),
  ]
  // Axe Casablanca → Rabat : grille plus spécifique (zones de départ et d'arrivée), elle l'emporte sur la nationale.
  if (db.zones.length >= 2) {
    rateCards.push(card('of-atlas-1', atlasTenant, 0, 5, 30, 5.5, 35, {}, { originZoneId: db.zones[0].id, destinationZoneId: db.zones[1].id }))
  }
  db.market = { others, offers, rateCards, bookings: [] }
  return db.market
}

/** Zones de couverture d'un transporteur (tenant). */
export const zonesOf = (db, tenantId) => (tenantId === db.profile.tenantId ? db.zones : db.market.others.find((c) => c.id === tenantId)?.zones ?? [])

/** Nom commercial d'un transporteur (tenant). */
export const carrierNameOf = (db, tenantId) =>
  tenantId === db.profile.tenantId ? db.profile.displayName : db.market.others.find((c) => c.id === tenantId)?.displayName ?? '—'

/** Transporteur réservable : profil publié et entreprise active (RG-VIS-01). */
export function isCarrierListed(db, tenantId) {
  if (tenantId === db.profile.tenantId) return db.profile.marketplaceStatus === 'PUBLISHED' && db.tenant.status === 'ACTIVE'
  const c = db.market.others.find((x) => x.id === tenantId)
  return !!c && c.marketplaceStatus === 'PUBLISHED' && c.tenantStatus === 'ACTIVE'
}

/** État d'une grille à une date (RateCardView.state). */
export function cardState(c, day = isoDay()) {
  if (c.validTo && c.validTo < day) return 'EXPIRED'
  return c.validFrom > day ? 'SCHEDULED' : 'ACTIVE'
}

function contains(zone, place) {
  const country = norm(zone.countryCode)
  if (country && country !== norm(place.countryCode)) return false
  const [city, region, zCity, zRegion] = [norm(place.city), norm(place.region), norm(zone.city), norm(zone.region)]
  const postalCodes = zone.postalCodes ?? []
  if (!zCity && !zRegion && !postalCodes.length) return true
  if (zCity && zCity === city) return true
  if (zRegion && (zRegion === region || zRegion === city)) return true
  const postal = norm(place.postalCode).replaceAll(' ', '')
  return !!postal && postalCodes.some((p) => norm(p).replaceAll(' ', '') === postal)
}

/** Zones couvrant un lieu ; null si une zone exclue le couvre ou si aucune zone ne le couvre (RG-VIS-02). */
function matchingZones(zones, place) {
  if (zones.some((z) => z.excluded && contains(z, place))) return null
  const ids = zones.filter((z) => !z.excluded && contains(z, place)).map((z) => z.id)
  return ids.length ? new Set(ids) : null
}

const longestSide = (p) => {
  const sides = [p.lengthCm, p.widthCm, p.heightCm].filter((v) => v != null).map(Number)
  return sides.length ? Math.max(...sides) : null
}

/**
 * Prix d'une offre pour un trajet et un colis : { price: QuoteBreakdown } ou { reason }.
 * @param parcel { weightKg, lengthCm, widthCm, heightCm, fragile, declaredValue, insured, pickupDate }
 */
export function priceOffer(offer, cards, zones, origin, destination, parcel, day = isoDay()) {
  const weight = Number(parcel.weightKg)
  const side = longestSide(parcel)
  if ((offer.maxWeightKg != null && weight > offer.maxWeightKg) || (offer.maxLengthCm != null && side != null && side > offer.maxLengthCm)) {
    return { reason: 'LIMITS_EXCEEDED' }
  }
  if (norm(origin.countryCode) !== norm(destination.countryCode) && offer.scope === 'NATIONAL') return { reason: 'INTERNATIONAL_NOT_OFFERED' }
  const from = matchingZones(zones, origin)
  const to = matchingZones(zones, destination)
  if (!from || !to) return { reason: 'OUT_OF_ZONE' }

  const weightsFor = (c) => {
    const real = Math.ceil(weight * 1000) / 1000
    const dims = [parcel.lengthCm, parcel.widthCm, parcel.heightCm]
    const volumetric = c.volumetricDivisor && dims.every((d) => d != null) ? Math.ceil((dims.reduce((a, b) => a * Number(b), 1) / c.volumetricDivisor) * 1000) / 1000 : 0
    return { real, volumetric, chargeable: Math.max(real, volumetric) }
  }
  const specificity = (c) => (c.originZoneId ? 1 : 0) + (c.destinationZoneId ? 1 : 0)
  const best = cards
    .filter((c) => c.serviceOfferId === offer.id && cardState(c, day) === 'ACTIVE')
    .filter((c) => (!c.originZoneId || from.has(c.originZoneId)) && (!c.destinationZoneId || to.has(c.destinationZoneId)))
    .map((c) => ({ c, w: weightsFor(c) }))
    .filter(({ c, w }) => w.chargeable >= c.weightFromKg && (c.weightToKg == null || w.chargeable < c.weightToKg))
    .sort((a, b) => specificity(b.c) - specificity(a.c) || b.c.validFrom.localeCompare(a.c.validFrom))[0]
  if (!best) return { reason: 'NO_RATE' }

  const { c, w } = best
  const s = c.surcharges ?? {}
  const lines = []
  let base = round2(c.basePrice + c.pricePerKg * w.chargeable)
  if (c.minimumPrice != null && base < c.minimumPrice) base = c.minimumPrice
  lines.push({ category: 'BASE', code: 'FREIGHT', amount: base })
  let surcharges = 0
  const add = (category, code, amount) => {
    if (!amount) return 0
    const a = round2(amount)
    lines.push({ category, code, amount: a })
    return a
  }
  surcharges += add('SURCHARGE', 'FUEL', s.fuelPercent ? (base * s.fuelPercent) / 100 : 0)
  surcharges += add('SURCHARGE', 'REMOTE_AREA', s.remoteAreaAmount)
  if (parcel.fragile) surcharges += add('SURCHARGE', 'FRAGILE', s.fragileAmount)
  const pickup = parcel.pickupDate ? new Date(parcel.pickupDate) : new Date(day)
  if (pickup.getDay() === 6) surcharges += add('SURCHARGE', 'SATURDAY', s.saturdayAmount)
  const options = parcel.insured && parcel.declaredValue && s.insurancePercent ? add('OPTION', 'INSURANCE', (parcel.declaredValue * s.insurancePercent) / 100) : 0
  const tax = round2((base + surcharges + options) * VAT_RATE)
  if (tax > 0) lines.push({ category: 'TAX', code: 'VAT', amount: tax })
  return {
    price: {
      serviceOfferId: offer.id, rateCardId: c.id, realWeightKg: w.real, volumetricWeightKg: w.volumetric, chargeableWeightKg: w.chargeable,
      base, surcharges: round2(surcharges), options, tax, discount: 0, total: round2(base + surcharges + options + tax), currency: c.currency,
      vatRate: VAT_RATE, lines,
    },
  }
}

/** OfferEstimate : offre + prix (ou motif d'indisponibilité). */
export function estimate(db, offer, origin, destination, parcel) {
  const { price, reason } = priceOffer(offer, db.market.rateCards, zonesOf(db, offer.tenantId), origin, destination, parcel)
  return {
    offerId: offer.id, offerName: offer.name, carrierId: offer.carrierId, carrierTenantId: offer.tenantId, carrierName: carrierNameOf(db, offer.tenantId),
    serviceType: offer.serviceType, transportMode: offer.transportMode, estimatedDaysMin: offer.estimatedDaysMin, estimatedDaysMax: offer.estimatedDaysMax,
    homePickup: offer.homePickup, relayDropoff: offer.relayDropoff, codAllowed: offer.codAllowed, autoAccept: offer.acceptanceMode === 'AUTO',
    price: price ?? null, unavailableReason: price ? null : reason,
  }
}

/** Tri du comparateur : offres chiffrées de la moins chère à la plus chère, puis offres indisponibles. */
export const byPrice = (a, b) => (a.price ? 0 : 1) - (b.price ? 0 : 1) || (a.price?.total ?? 0) - (b.price?.total ?? 0) || a.offerName.localeCompare(b.offerName)
