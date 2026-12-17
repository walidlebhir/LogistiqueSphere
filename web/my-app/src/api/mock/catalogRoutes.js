/**
 * Routes simulées de la marketplace publique (MarketplaceCatalogController du backend) :
 * GET /api/v1/public/marketplace/carriers et /carriers/:carrierId, sans authentification.
 * Mêmes règles que MarketplaceService / CatalogMatcher :
 * - RG-VIS-01 : seuls les transporteurs PUBLISHED dont l'entreprise est ACTIVE sont visibles (sinon 404) ;
 * - RG-VIS-02 : une zone exclue retire le transporteur d'une recherche par ville ;
 * - seules les offres PUBLISHED et les avis APPROVED sont renvoyés ;
 * - la flotte n'est jamais listée : seulement des capacités agrégées (spec 02 §2).
 * Atlas Express reprend le profil, les zones et la flotte de l'espace transporteur simulé (db.profile, db.zones,
 * db.vehicles) : publier ou masquer le profil dans « Vitrine marketplace » se voit aussitôt ici.
 */
import { initMarket } from './market'

const P = '/api/v1/public/marketplace'
const SUMMARY_LENGTH = 220

const slot = (day, opens, closes) => ({ day, opens, closes })
const WEEK = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']
const zone = (name, region, city, excluded = false) => ({ name, countryCode: 'MA', region, city, excluded })
const offer = (id, name, serviceType, maxWeightKg, maxLengthCm, homePickup, relayDropoff, codAllowed, min, max, status = 'PUBLISHED') => ({
  id, name, serviceType, transportMode: 'ROAD', scope: 'NATIONAL', maxWeightKg, maxLengthCm, homePickup, relayDropoff, codAllowed,
  estimatedDaysMin: min, estimatedDaysMax: max, status,
})
const vehicle = (type, maxWeightKg, maxVolumeM3, equipment = [], status = 'AVAILABLE') => ({ type, maxWeightKg, maxVolumeM3, equipment, status, archivedAt: null })
const review = (rating, comment, carrierReply, daysAgo, moderationStatus = 'APPROVED') => ({
  rating, comment, carrierReply, moderationStatus, createdAt: new Date(Date.now() - daysAgo * 86_400_000).toISOString(),
})

/** Autres entreprises de livraison de la plateforme (données publiques et privées simulées). */
function seedOthers() {
  return [
    {
      id: '0190b000-0000-7000-8000-000000000012', tenantStatus: 'ACTIVE', marketplaceStatus: 'PUBLISHED',
      legalName: 'Badr Logistique SA', displayName: 'Badr Logistique', logoUrl: null,
      description: 'Transport de marchandises et messagerie entre le Nord et le Centre du Maroc. Lots complets, palettes et colis volumineux, avec hayon élévateur. Enlèvement en entrepôt et livraison sur rendez-vous.',
      publicEmail: 'contact@badr.test', publicPhone: '+212 539 00 00 00',
      openingHours: [...WEEK.slice(0, 4).map((d) => slot(d, '08:00', '18:00')), slot('FRIDAY', '08:00', '17:00')],
      terms: 'Marchandise emballée par l’expéditeur. Responsabilité limitée à la valeur déclarée. Réclamation sous 48 h.',
      ratingAvg: 4.5, ratingCount: 2,
      zones: [zone('Casablanca', null, 'Casablanca'), zone('Fès', 'Fès-Meknès', 'Fès'), zone('Région du Nord', 'Tanger-Tétouan-Al Hoceïma', null),
        zone('Tanger', null, 'Tanger'), zone('Tétouan (non desservie)', null, 'Tétouan', true)],
      offers: [offer('of-badr-1', 'Fret palettes Nord-Centre', 'FREIGHT', 12000, 1360, true, false, false, 2, 4),
        offer('of-badr-2', 'Messagerie standard', 'STANDARD', 50, 150, true, false, true, 2, 3)],
      vehicles: [vehicle('SEMI_TRAILER', 25000, 90, ['TAIL_LIFT']), vehicle('TRUCK', 12000, 45, ['TAIL_LIFT'], 'IN_USE'),
        vehicle('VAN', 1500, 16), vehicle('VAN', 1500, 16, [], 'MAINTENANCE')],
      reviews: [review(5, 'Deux palettes livrées à Fès sans casse, chauffeur très professionnel.', 'Au plaisir de vous revoir.', 11),
        review(4, 'Bon service, prévenir un peu plus tôt de l’heure de passage.', null, 1)],
    },
    {
      id: '0190b000-0000-7000-8000-000000000013', tenantStatus: 'ACTIVE', marketplaceStatus: 'PUBLISHED',
      legalName: 'Oasis Froid SARL', displayName: 'Oasis Froid', logoUrl: null,
      description: 'Spécialiste du transport sous température dirigée (0 à 4 °C et surgelé) dans la région Souss-Massa : produits frais, pharmacie, restauration.',
      publicEmail: 'contact@oasis.test', publicPhone: '+212 528 00 00 00',
      openingHours: [slot('MONDAY', '06:00', '14:00'), slot('WEDNESDAY', '06:00', '14:00'), slot('FRIDAY', '06:00', '14:00'), slot('SATURDAY', '06:00', '12:00')],
      terms: 'Chaîne du froid garantie et tracée. Toute rupture constatée à la livraison doit être signalée sur le bon.',
      ratingAvg: null, ratingCount: 0,
      zones: [zone('Agadir', null, 'Agadir'), zone('Souss-Massa', 'Souss-Massa', null), zone('Tiznit (non desservie)', null, 'Tiznit', true)],
      offers: [offer('of-oasis-1', 'Frais 0-4 °C jour même', 'SPECIALIZED', 1500, 240, true, false, false, 0, 1)],
      vehicles: [vehicle('TRUCK', 5000, 22, ['REFRIGERATED']), vehicle('VAN', 1000, 10, ['REFRIGERATED'])],
      reviews: [],
    },
    {
      // RG-VIS-01 : profil resté PUBLISHED mais entreprise suspendue → jamais visible.
      id: '0190b000-0000-7000-8000-000000000014', tenantStatus: 'SUSPENDED', marketplaceStatus: 'PUBLISHED',
      legalName: 'Sahara Cargo SARL', displayName: 'Sahara Cargo', description: 'Fret vers le Sud.', ratingAvg: 3, ratingCount: 1,
      zones: [zone('Laâyoune', null, 'Laâyoune')], offers: [offer('of-sahara-1', 'Fret Sud', 'FREIGHT', 20000, null, true, false, false, 3, 6)],
      vehicles: [], reviews: [], openingHours: [],
    },
    {
      // Profil masqué → jamais visible.
      id: '0190b000-0000-7000-8000-000000000015', tenantStatus: 'ACTIVE', marketplaceStatus: 'HIDDEN',
      legalName: 'Rif Coursiers SARL', displayName: 'Rif Coursiers', description: 'Coursiers à moto à Al Hoceïma.', ratingAvg: null, ratingCount: 0,
      zones: [zone('Al Hoceïma', null, 'Al Hoceïma')], offers: [], vehicles: [], reviews: [], openingHours: [],
    },
  ]
}

/** Minuscules, sans accents ni espaces superflus (comme CatalogMatcher.normalize). */
const norm = (v) => String(v ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim().replace(/\s+/g, ' ')

/** RG-VIS-02 : la zone exclue l'emporte ; une ville vide ne filtre rien. */
function covers(zones, place) {
  const wanted = norm(place)
  if (!wanted) return true
  const hit = (z) => wanted === norm(z.city) || wanted === norm(z.region)
  if (zones.some((z) => z.excluded && hit(z))) return false
  return zones.some((z) => !z.excluded && hit(z))
}

const summary = (text) => {
  if (!text?.trim()) return null
  const t = text.trim()
  if (t.length <= SUMMARY_LENGTH) return t
  const cut = t.lastIndexOf(' ', SUMMARY_LENGTH)
  return `${t.slice(0, cut > 0 ? cut : SUMMARY_LENGTH).trim()}…`
}

/** Capacités agrégées : véhicules opérationnels (disponibles ou en tournée, documents valides, non archivés). */
function capabilities(vehicles) {
  const todayIso = new Date().toLocaleDateString('sv-SE')
  const expired = (v) => (v.insuranceExpiry && v.insuranceExpiry < todayIso) || (v.inspectionExpiry && v.inspectionExpiry < todayIso)
  const ops = vehicles.filter((v) => !v.archivedAt && ['AVAILABLE', 'IN_USE'].includes(v.status) && !expired(v))
  if (!ops.length) return { operationalVehicles: 0, categories: [], maxPayloadKg: null, maxVolumeM3: null, equipment: [] }
  const order = ['MOTORBIKE', 'VAN', 'TRUCK', 'SEMI_TRAILER']
  const categories = order
    .map((type) => ops.filter((v) => v.type === type))
    .filter((list) => list.length)
    .map((list) => ({ type: list[0].type, count: list.length, maxPayloadKg: Math.max(...list.map((v) => v.maxWeightKg)) }))
  return {
    operationalVehicles: ops.length, categories,
    maxPayloadKg: Math.max(...ops.map((v) => v.maxWeightKg)), maxVolumeM3: Math.max(...ops.map((v) => v.maxVolumeM3)),
    equipment: [...new Set(ops.flatMap((v) => v.equipment ?? []))].sort(),
  }
}

export function catalogRoutes({ db, fail, page }) {
  const others = seedOthers()
  // Offres et grilles partagées avec l'espace transporteur (« Mes offres ») et la réservation : voir market.js.
  const market = initMarket(db, others)
  const offersOf = (tenantId) => market.offers.filter((o) => o.tenantId === tenantId)

  /** Atlas Express = l'espace transporteur simulé ; ses offres et avis publics sont fixés ici. */
  const atlas = () => ({
    ...db.profile,
    tenantStatus: db.tenant.status,
    zones: db.zones,
    vehicles: db.vehicles,
    offers: offersOf(db.profile.tenantId),
    reviews: [review(5, 'Colis récupéré à domicile le matin, livré à Rabat le lendemain. Parfait.', 'Merci pour votre confiance !', 17),
      review(4, 'Point relais pratique, un jour de retard sur l’estimation.', null, 9),
      review(1, 'Avis rejeté par la modération : ne doit pas apparaître.', null, 4, 'REJECTED')],
  })

  /** RG-VIS-01 */
  const listed = () => [atlas(), ...others.map((c) => ({ ...c, offers: offersOf(c.id) }))].filter((c) => c.marketplaceStatus === 'PUBLISHED' && c.tenantStatus === 'ACTIVE')
  const published = (c) => c.offers.filter((o) => o.status === 'PUBLISHED').map((o) => ({
    id: o.id, name: o.name, serviceType: o.serviceType, transportMode: o.transportMode, scope: o.scope, maxWeightKg: o.maxWeightKg,
    maxLengthCm: o.maxLengthCm, homePickup: o.homePickup, relayDropoff: o.relayDropoff, codAllowed: o.codAllowed,
    estimatedDaysMin: o.estimatedDaysMin, estimatedDaysMax: o.estimatedDaysMax,
  }))

  const card = (c) => {
    const offers = published(c)
    const min = offers.map((o) => o.estimatedDaysMin).filter((d) => d != null)
    const max = offers.map((o) => o.estimatedDaysMax).filter((d) => d != null)
    return {
      id: c.id, displayName: c.displayName, logoUrl: c.logoUrl ?? null, summary: summary(c.description),
      ratingAvg: c.ratingAvg ?? null, ratingCount: c.ratingCount ?? 0,
      cities: [...new Set(c.zones.filter((z) => !z.excluded).map((z) => z.city || z.region).filter(Boolean))],
      serviceTypes: [...new Set(offers.map((o) => o.serviceType))].sort(),
      homePickup: offers.some((o) => o.homePickup), relayDropoff: offers.some((o) => o.relayDropoff), cod: offers.some((o) => o.codAllowed),
      minDays: min.length ? Math.min(...min) : null, maxDays: max.length ? Math.max(...max) : null,
      vehicleTypes: capabilities(c.vehicles).categories.map((x) => x.type), offerCount: offers.length,
    }
  }

  const matches = (c, k, q) => {
    const text = norm(q.q)
    if (text && !norm(k.displayName).includes(text) && !norm(c.description).includes(text)) return false
    if (!covers(c.zones, q.city)) return false
    if (q.serviceType && !k.serviceTypes.includes(String(q.serviceType).toUpperCase())) return false
    if (String(q.homePickup) === 'true' && !k.homePickup) return false
    if (String(q.relayDropoff) === 'true' && !k.relayDropoff) return false
    if (String(q.cod) === 'true' && !k.cod) return false
    if (q.minRating != null && (k.ratingAvg == null || k.ratingAvg < Number(q.minRating))) return false
    return true
  }

  const byName = (a, b) => norm(a.displayName).localeCompare(norm(b.displayName))
  const SORTS = {
    RATING: (a, b) => (b.ratingAvg ?? -1) - (a.ratingAvg ?? -1) || b.ratingCount - a.ratingCount || byName(a, b),
    DELAY: (a, b) => (a.minDays ?? 99) - (b.minDays ?? 99) || byName(a, b),
    NAME: byName,
  }

  return [
    ['get', `${P}/carriers`, ({ query }) => {
      const sort = query.sort ?? 'RATING'
      if (!SORTS[sort]) fail(400, 'VALIDATION_ERROR', 'Paramètre invalide : sort')
      if (query.minRating != null && (Number(query.minRating) < 0 || Number(query.minRating) > 5)) {
        fail(422, 'BUSINESS_RULE', 'La note minimale doit être comprise entre 0 et 5')
      }
      const items = listed().map((c) => [c, card(c)]).filter(([c, k]) => matches(c, k, query)).map(([, k]) => k).sort(SORTS[sort])
      return page(items, query)
    }, { public: true }],

    ['get', `${P}/carriers/:carrierId`, ({ params }) => {
      const c = listed().find((x) => x.id === params.carrierId)
      if (!c) fail(404, 'NOT_FOUND', 'Transporteur introuvable')
      return {
        id: c.id, legalName: c.legalName, displayName: c.displayName, logoUrl: c.logoUrl ?? null, description: c.description,
        publicEmail: c.publicEmail ?? null, publicPhone: c.publicPhone ?? null, openingHours: c.openingHours ?? [], terms: c.terms ?? null,
        ratingAvg: c.ratingAvg ?? null, ratingCount: c.ratingCount ?? 0,
        zones: c.zones.map(({ name, countryCode, region, city, excluded }) => ({ name, countryCode, region, city, excluded })),
        offers: published(c), fleet: capabilities(c.vehicles),
        reviews: c.reviews.filter((r) => r.moderationStatus === 'APPROVED').map(({ moderationStatus: _m, ...r }) => r),
      }
    }, { public: true }],
  ]
}
