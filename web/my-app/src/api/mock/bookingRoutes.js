import { byPrice, cardState, carrierNameOf, estimate, isCarrierListed, norm, priceOffer, zonesOf } from './market'
import { mockParcelLabel } from './parcelLabelMock'

/**
 * Routes simulées des modules marketplace (offres du transporteur), pricing (grilles, simulateur, estimation publique)
 * et booking (réservation d'une demande d'expédition, file des demandes du transporteur). Mêmes chemins, DTO et codes
 * d'erreur que MarketplaceController, PricingController, PricingPublicController, BookingController et
 * CarrierBookingController. Les offres et grilles sont partagées avec la marketplace publique (market.js).
 */
const T = '/api/v1/tenants/:tenantId'
const ORG = '/api/v1/customers/me/organization'
const MANAGERS = ['SALES']
const SERVICE_TYPES = ['EXPRESS', 'STANDARD', 'PICKUP', 'RELAY', 'FREIGHT', 'SPECIALIZED']
const REJECTION_REASONS = ['ZONE_NOT_SERVED', 'CAPACITY', 'REFUSED_GOODS', 'OTHER']
const PENDING = ['QUOTED', 'PENDING_PAYMENT', 'PENDING_ACCEPTANCE']
/** Délai de la « modération LogiFlow » simulée : une offre soumise est publiée automatiquement. */
const MODERATION_DELAY_MS = 8000
const HOUR = 3_600_000

export function bookingRoutes(h) {
  const { db, fail, notFound, businessRule, requireFields, page, audit, nowIso } = h
  const M = db.market
  const B = db.b2b
  const today = () => new Date().toLocaleDateString('sv-SE')

  // ----------------------------------------------------------------- vues
  const offerView = ({ tenantId: _t, ...o }) => o
  const cardView = ({ tenantId: _t, ...c }) => ({ ...c, state: cardState(c) })
  const customerView = (b) => ({
    id: b.id, reference: b.reference, status: b.status, channel: 'MARKETPLACE', shipmentRequestId: b.shipmentRequestId,
    orderReference: b.orderReference, tenantId: b.tenantId, carrierName: carrierNameOf(db, b.tenantId), offerId: b.offerId, offerName: b.offerName,
    pickupMode: b.pickupMode, pickupSlotStart: b.pickupSlotStart, pickupSlotEnd: b.pickupSlotEnd, originCity: b.originCity,
    destinationCity: b.destinationCity, recipientName: b.recipientName, weightKg: b.weightKg, totalAmount: b.totalAmount, currency: b.currency,
    codAmount: b.codAmount, paymentMode: b.paymentMode, trackingNumber: b.trackingNumber, rejectionReason: b.rejectionReason,
    acceptanceDueAt: b.acceptanceDueAt, createdAt: b.createdAt, confirmedAt: b.confirmedAt, version: b.version,
  })
  const carrierView = (b) => {
    const { tenantId: _t, carrierName: _c, shipmentRequestId: _s, orderReference: _o, ...v } = customerView(b)
    return { ...v, instructions: b.instructions, destinationPostalCode: b.destinationPostalCode, lengthCm: b.lengthCm, widthCm: b.widthCm,
      heightCm: b.heightCm, contents: b.contents, declaredValue: b.declaredValue }
  }

  // ----------------------------------------------------------------- outils
  const version = (entity, raw) => {
    if (raw == null || raw === '') businessRule('VERSION_REQUIRED', 'Version obligatoire (rechargez la page)')
    if (Number(raw) !== entity.version) fail(409, 'STALE_VERSION', 'La ressource a été modifiée entre-temps ; rechargez')
  }
  const touch = (e) => Object.assign(e, { version: e.version + 1, updatedAt: nowIso() })
  const tenantOffer = (tenantId, offerId) => M.offers.find((o) => o.tenantId === tenantId && o.id === offerId) ?? notFound('Offre')
  const tenantCard = (tenantId, offerId, cardId) =>
    M.rateCards.find((c) => c.tenantId === tenantId && c.serviceOfferId === offerId && c.id === cardId) ?? notFound('Grille tarifaire')
  const bookable = (o) => o.status === 'PUBLISHED' && isCarrierListed(db, o.tenantId)
  const positive = (v) => (v == null || v === '' ? null : Number(v))
  const pickupSupported = (b) => b.status === 'CONFIRMED'
    && b.pickupMode === 'HOME_PICKUP' && ['STANDARD', 'EXPRESS'].includes(b.serviceType) && b.transportMode === 'ROAD'
    && b.scope === 'NATIONAL' && b.originCountry && b.originCountry === b.destinationCountry
    && b.deliveryProofMethod === 'SIGNATURE' && b.codAmount == null
    && b.originAddressId && b.destinationAddressId && b.offerId && b.offerName?.trim()
    && b.originCity?.trim() && b.destinationCity?.trim() && Number(b.weightKg) > 0
  const activePickup = (b) => db.missions.some((m) => m.type === 'PICKUP'
    && ['PLANNED', 'ASSIGNED', 'IN_PROGRESS'].includes(m.status) && (m.parcelIds ?? []).includes(b.parcelId))
  const pickupEligible = (b) => pickupSupported(b)
    && ['CREATED', 'READY_FOR_PICKUP'].includes(b.shipmentStatus ?? 'CREATED')
    && !activePickup(b)

  function validateOffer(body) {
    requireFields(body, ['name', 'serviceType', 'transportMode', 'scope'])
    if (!SERVICE_TYPES.includes(body.serviceType)) businessRule('INVALID_SERVICETYPE', 'Valeur invalide pour serviceType')
    if (body.estimatedDaysMin != null && body.estimatedDaysMax != null && Number(body.estimatedDaysMin) > Number(body.estimatedDaysMax)) {
      businessRule('INVALID_TRANSIT_TIME', 'Le délai minimal dépasse le délai maximal')
    }
    if (body.codMaxAmount != null && !body.codAllowed) businessRule('COD_NOT_ALLOWED', 'Plafond COD sans paiement à la livraison')
    const maxDeliveryAttempts = body.maxDeliveryAttempts ?? null
    if (maxDeliveryAttempts != null && (!Number.isInteger(maxDeliveryAttempts) || maxDeliveryAttempts < 1)) fail(400, 'VALIDATION_ERROR', 'Invalid attempt limit')
    const sla = body.responseSlaHours ?? 24
    if (sla < 1 || sla > 168) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { responseSlaHours: 'doit être entre 1 et 168' } })
    return {
      name: body.name.trim(), serviceType: body.serviceType, transportMode: body.transportMode, scope: body.scope,
      maxWeightKg: positive(body.maxWeightKg), maxLengthCm: positive(body.maxLengthCm), homePickup: !!body.homePickup, relayDropoff: !!body.relayDropoff,
      codAllowed: !!body.codAllowed, codMaxAmount: body.codAllowed ? positive(body.codMaxAmount) : null, currency: body.currency || 'MAD',
      estimatedDaysMin: positive(body.estimatedDaysMin), estimatedDaysMax: positive(body.estimatedDaysMax),
      acceptanceMode: body.acceptanceMode === 'AUTO' ? 'AUTO' : 'MANUAL', responseSlaHours: Number(sla), maxDeliveryAttempts,
    }
  }

  /** RG-COM-02 / 03 et chevauchement (RateCardService.create). */
  function validateCard(offer, body) {
    requireFields(body, ['weightFromKg', 'basePrice', 'pricePerKg', 'validFrom'])
    const c = {
      originZoneId: body.originZoneId || null, destinationZoneId: body.destinationZoneId || null, weightFromKg: Number(body.weightFromKg),
      weightToKg: positive(body.weightToKg), currency: body.currency || offer.currency, basePrice: Number(body.basePrice), pricePerKg: Number(body.pricePerKg),
      minimumPrice: positive(body.minimumPrice), volumetricDivisor: positive(body.volumetricDivisor),
      surcharges: body.surcharges ?? {}, validFrom: body.validFrom, validTo: body.validTo || null,
    }
    if (c.validFrom < today()) businessRule('RATE_CARD_IN_PAST', "La date d'effet ne peut pas être passée")
    if (c.validTo && c.validTo < c.validFrom) businessRule('RATE_CARD_PERIOD', 'La date de fin précède la date de début')
    if (c.currency !== offer.currency) businessRule('RATE_CARD_CURRENCY', `La grille doit être en ${offer.currency}, devise de l'offre`)
    if (c.weightToKg != null && c.weightToKg <= c.weightFromKg) businessRule('RATE_CARD_WEIGHT', 'Tranche de poids invalide')
    if (!(c.basePrice > 0 || c.pricePerKg > 0)) businessRule('RATE_CARD_PRICE', 'Le prix de base ou le prix au kilo doit être positif')
    const zones = zonesOf(db, offer.tenantId)
    for (const z of [c.originZoneId, c.destinationZoneId].filter(Boolean)) {
      const zone = zones.find((x) => x.id === z) ?? notFound('Zone de couverture')
      if (zone.excluded) businessRule('EXCLUDED_ZONE', 'Une zone exclue ne peut pas porter de tarif')
    }
    return c
  }

  const sameRoute = (a, b) => a.originZoneId === b.originZoneId && a.destinationZoneId === b.destinationZoneId
  const overlapsWeight = (a, b) => a.weightFromKg < (b.weightToKg ?? Infinity) && b.weightFromKg < (a.weightToKg ?? Infinity)
  const overlapsPeriod = (a, b) => a.validFrom <= (b.validTo ?? '9999-12-31') && b.validFrom <= (a.validTo ?? '9999-12-31')
  const dayBefore = (iso) => new Date(new Date(iso).getTime() - 86_400_000).toLocaleDateString('sv-SE')

  // ----------------------------------------------------------------- client professionnel
  const member = (userId) => {
    const c = B.customers.find((x) => x.userId === userId)
    if (!c) fail(403, 'BUSINESS_ACCOUNT_REQUIRED', 'Réservé aux clients professionnels')
    if (c.membershipStatus !== 'ACTIVE') fail(403, 'MEMBERSHIP_REVOKED', "Vous ne faites plus partie de l'organisation")
    return c
  }
  const orgOf = (c) => B.organizations.find((o) => o.id === c.organizationId)
  const orgRequest = (c, id) => B.requests.find((r) => r.id === id && (r.organizationId ?? c.organizationId) === c.organizationId)
  const origin = (c) => {
    const a = orgOf(c).billingAddress
    if (!a?.city) businessRule('SENDER_ADDRESS_REQUIRED', "Renseignez l'adresse de l'organisation (lieu d'enlèvement)")
    return { city: a.city, region: a.region, postalCode: a.postalCode, countryCode: a.countryCode }
  }
  const destination = (r) => ({ city: r.city, region: null, postalCode: r.postalCode, countryCode: r.countryCode })
  const parcel = (r, insured = false, pickupDate = null) => ({
    weightKg: r.weightKg, lengthCm: r.lengthCm, widthCm: r.widthCm, heightCm: r.heightCm, fragile: false,
    declaredValue: r.declaredValue, insured, pickupDate,
  })
  /** BookingService.incompatibility : transporteur imposé, COD. */
  const incompatibility = (r, o) => {
    if (r.carrierStrategy === 'FIXED_CARRIER' && r.carrierTenantId && r.carrierTenantId !== o.tenantId) return 'CARRIER_IMPOSED'
    if (r.codAmount) {
      if (!o.codAllowed) return 'COD_NOT_ALLOWED'
      if (o.currency !== r.currency) return 'COD_CURRENCY'
      if (o.codMaxAmount != null && r.codAmount > o.codMaxAmount) return 'COD_LIMIT_EXCEEDED'
    }
    return null
  }
  const tracking = () => `LS${String(Math.floor(Math.random() * 1e12)).padStart(12, '0')}`
  const newReference = () => `BK-${new Date().toISOString().slice(2, 10).replaceAll('-', '')}-${crypto.randomUUID().slice(0, 6).toUpperCase()}`

  function createBooking(c, r, o, cmd, price, now) {
    const due = new Date(now.getTime() + o.responseSlaHours * HOUR).toISOString()
    const b = {
      id: crypto.randomUUID(), reference: newReference(), tenantId: o.tenantId, organizationId: c.organizationId, customerId: c.customerId,
      shipmentRequestId: r.id, orderReference: r.orderReference, offerId: o.id, offerName: o.name, maxDeliveryAttempts: o.maxDeliveryAttempts ?? 3, pickupMode: cmd.pickupMode,
      serviceType: o.serviceType, transportMode: o.transportMode, scope: o.scope,
      originCountry: orgOf(c).billingAddress.countryCode, destinationCountry: r.countryCode,
      originAddressId: orgOf(c).billingAddress.id, destinationAddressId: crypto.randomUUID(),
      deliveryProofMethod: r.codAmount == null && !(Number(r.declaredValue) > 0) ? 'SIGNATURE' : null,
      shipmentId: crypto.randomUUID(), parcelId: crypto.randomUUID(),
      pickupSlotStart: cmd.pickupSlotStart ?? null, pickupSlotEnd: cmd.pickupSlotEnd ?? null, instructions: cmd.instructions || null,
      originCity: orgOf(c).billingAddress.city, destinationCity: r.city, destinationPostalCode: r.postalCode, recipientName: r.recipientName,
      weightKg: r.weightKg, lengthCm: r.lengthCm, widthCm: r.widthCm, heightCm: r.heightCm, contents: r.contents, declaredValue: r.declaredValue,
      totalAmount: price.total, currency: price.currency, codAmount: r.codAmount ?? null, paymentMode: cmd.paymentMode || 'ON_ACCOUNT',
      trackingNumber: null, rejectionReason: null, acceptanceDueAt: null, createdAt: now.toISOString(), confirmedAt: null, version: 0,
      status: 'PENDING_ACCEPTANCE',
    }
    if (b.paymentMode === 'ONLINE') b.status = 'PENDING_PAYMENT'
    else if (o.acceptanceMode === 'AUTO') Object.assign(b, { status: 'CONFIRMED', confirmedAt: now.toISOString(), trackingNumber: tracking() })
    else b.acceptanceDueAt = due
    return b
  }

  /** Fin de réservation : la demande redevient READY (ShipmentRequest.release) et le quota est rendu. */
  function release(b, status, reason) {
    Object.assign(b, { status, rejectionReason: reason, acceptanceDueAt: null, version: b.version + 1 })
    const r = B.requests.find((x) => x.id === b.shipmentRequestId)
    if (r && r.bookingId === b.id) Object.assign(r, { status: 'READY', bookingId: null, version: r.version + 1 })
    if (b.tenantId === db.profile.tenantId) db.usageCounters.SHIPMENTS = Math.max(0, db.usageCounters.SHIPMENTS - 1)
  }

  /** BookingSlaJob simulé : refus automatique des demandes sans réponse à l'échéance (US-ADM-06). */
  function expireOverdue() {
    const now = nowIso()
    for (const b of M.bookings) if (b.status === 'PENDING_ACCEPTANCE' && b.acceptanceDueAt && b.acceptanceDueAt < now) release(b, 'REJECTED', 'SLA_EXPIRED')
  }

  // ----------------------------------------------------------------- données de démonstration
  ;(function seedBookings() {
    if (M.bookings.length) return
    const c = B.customers[0]
    const atlas = M.offers.find((o) => o.id === 'of-atlas-1')
    const ready = B.requests.filter((r) => r.status === 'READY' && ['Casablanca', 'Rabat'].includes(r.city)).slice(0, 3)
    ready.forEach((r, i) => {
      const { price } = priceOffer(atlas, M.rateCards, db.zones, origin(c), destination(r), parcel(r))
      if (!price) return
      const at = new Date(Date.now() - (i + 2) * HOUR)
      const b = createBooking(c, r, atlas, { pickupMode: 'HOME_PICKUP', paymentMode: 'ON_ACCOUNT' }, price, at)
      if (i === 2) Object.assign(b, { status: 'CONFIRMED', confirmedAt: new Date(at.getTime() + HOUR).toISOString(), trackingNumber: tracking(), acceptanceDueAt: null })
      M.bookings.push(b)
      Object.assign(r, { status: 'BOOKED', bookingId: b.id, version: r.version + 1 })
    })
  })()

  return [
    // ===== Offres du transporteur (US-COM-03, MarketplaceController) ================================
    ['get', `${T}/offers`, ({ params }) => M.offers.filter((o) => o.tenantId === params.tenantId).map(offerView), { roles: MANAGERS }],
    ['get', `${T}/offers/:offerId`, ({ params }) => offerView(tenantOffer(params.tenantId, params.offerId)), { roles: MANAGERS }],
    ['post', `${T}/offers`, ({ params, body, userId }) => {
      const o = { id: crypto.randomUUID(), tenantId: params.tenantId, carrierId: db.profile.id, ...validateOffer(body), status: 'DRAFT',
        rejectionReason: null, updatedAt: nowIso(), version: 0 }
      M.offers.unshift(o)
      audit(userId, 'SERVICE_OFFER_CREATED', 'SERVICE_OFFER', o.id, o.name)
      return offerView(o)
    }, { roles: MANAGERS, status: 201 }],
    ['put', `${T}/offers/:offerId`, ({ params, body, userId }) => {
      const o = tenantOffer(params.tenantId, params.offerId)
      version(o, body.version)
      if (o.status === 'PENDING_VALIDATION') fail(409, 'OFFER_UNDER_REVIEW', "L'offre est en cours de validation par LogiFlow")
      Object.assign(o, validateOffer(body))
      touch(o)
      audit(userId, 'SERVICE_OFFER_UPDATED', 'SERVICE_OFFER', o.id, o.status)
      return offerView(o)
    }, { roles: MANAGERS }],
    ['post', `${T}/offers/:offerId/submit`, ({ params, query, userId }) => {
      const o = tenantOffer(params.tenantId, params.offerId)
      version(o, query.version)
      if (db.tenant.status !== 'ACTIVE') businessRule('TENANT_NOT_ACTIVE', "L'entreprise doit être validée avant de publier des offres")
      if (!db.zones.some((z) => !z.excluded)) businessRule('COVERAGE_ZONE_REQUIRED', "Définissez au moins une zone de couverture avant de soumettre l'offre")
      if (!M.rateCards.some((c) => c.serviceOfferId === o.id && cardState(c) !== 'EXPIRED')) {
        businessRule('RATE_CARD_REQUIRED', "Ajoutez une grille tarifaire valide avant de soumettre l'offre")
      }
      if (o.status !== 'DRAFT') fail(409, 'INVALID_TRANSITION', `Transition interdite : ${o.status} -> PENDING_VALIDATION`)
      Object.assign(o, { status: 'PENDING_VALIDATION', rejectionReason: null })
      touch(o)
      audit(userId, 'SERVICE_OFFER_SUBMITTED', 'SERVICE_OFFER', o.id)
      // Modération LogiFlow simulée (/internal/offers/{id}/publish).
      setTimeout(() => { if (o.status === 'PENDING_VALIDATION') touch(Object.assign(o, { status: 'PUBLISHED' })) }, MODERATION_DELAY_MS)
      return offerView(o)
    }, { roles: MANAGERS }],
    ['post', `${T}/offers/:offerId/suspend`, ({ params, query, userId }) => {
      const o = tenantOffer(params.tenantId, params.offerId)
      version(o, query.version)
      if (o.status !== 'PUBLISHED') fail(409, 'INVALID_TRANSITION', `Transition interdite : ${o.status} -> SUSPENDED`)
      touch(Object.assign(o, { status: 'SUSPENDED' }))
      audit(userId, 'SERVICE_OFFER_SUSPENDED', 'SERVICE_OFFER', o.id)
      return offerView(o)
    }, { roles: MANAGERS }],
    ['post', `${T}/offers/:offerId/resume`, ({ params, query, userId }) => {
      const o = tenantOffer(params.tenantId, params.offerId)
      version(o, query.version)
      if (o.status !== 'SUSPENDED') fail(409, 'OFFER_NOT_SUSPENDED', 'Seule une offre suspendue peut être réactivée')
      touch(Object.assign(o, { status: 'PUBLISHED' }))
      audit(userId, 'SERVICE_OFFER_RESUMED', 'SERVICE_OFFER', o.id)
      return offerView(o)
    }, { roles: MANAGERS }],

    // ===== Grilles tarifaires et simulateur (US-COM-04 / 06, PricingController) =======================
    ['get', `${T}/offers/:offerId/rate-cards`, ({ params }) => {
      tenantOffer(params.tenantId, params.offerId)
      return M.rateCards.filter((c) => c.serviceOfferId === params.offerId)
        .sort((a, b) => a.weightFromKg - b.weightFromKg || a.validFrom.localeCompare(b.validFrom)).map(cardView)
    }, { roles: MANAGERS }],
    ['post', `${T}/offers/:offerId/rate-cards`, ({ params, body, userId }) => {
      const o = tenantOffer(params.tenantId, params.offerId)
      const c = { id: crypto.randomUUID(), tenantId: params.tenantId, serviceOfferId: o.id, ...validateCard(o, body) }
      const siblings = M.rateCards.filter((x) => x.serviceOfferId === o.id && cardState(x) !== 'EXPIRED' && sameRoute(x, c) && overlapsWeight(x, c))
      for (const x of siblings) {
        if (!overlapsPeriod(x, c)) continue
        // US-COM-06 : nouvelle grille de la même tranche à une date future → l'actuelle se termine la veille.
        if (x.weightFromKg === c.weightFromKg && x.weightToKg === c.weightToKg && x.validFrom < c.validFrom && !x.validTo) x.validTo = dayBefore(c.validFrom)
        else businessRule('RATE_CARD_OVERLAP', `Cette tranche chevauche une grille existante (${x.weightFromKg}–${x.weightToKg ?? '∞'} kg)`)
      }
      M.rateCards.push(c)
      audit(userId, 'RATE_CARD_CREATED', 'RATE_CARD', c.id, o.name)
      return cardView(c)
    }, { roles: MANAGERS, status: 201 }],
    ['post', `${T}/offers/:offerId/rate-cards/:cardId/close`, ({ params, query, userId }) => {
      const c = tenantCard(params.tenantId, params.offerId, params.cardId)
      const lastDay = query.lastDay ?? today()
      if (lastDay < today()) businessRule('RATE_CARD_IN_PAST', 'La date de fin ne peut pas être passée')
      if (cardState(c) === 'EXPIRED') fail(409, 'RATE_CARD_EXPIRED', 'Cette grille est déjà terminée')
      c.validTo = lastDay
      audit(userId, 'RATE_CARD_CLOSED', 'RATE_CARD', c.id, lastDay)
      return cardView(c)
    }, { roles: MANAGERS }],
    ['delete', `${T}/offers/:offerId/rate-cards/:cardId`, ({ params, userId }) => {
      const c = tenantCard(params.tenantId, params.offerId, params.cardId)
      if (cardState(c) !== 'SCHEDULED') fail(409, 'RATE_CARD_IN_USE', 'Grille déjà en vigueur : terminez-la au lieu de la supprimer')
      M.rateCards.splice(M.rateCards.indexOf(c), 1)
      audit(userId, 'RATE_CARD_DELETED', 'RATE_CARD', c.id)
      return null
    }, { roles: MANAGERS, status: 204 }],
    ['post', `${T}/offers/:offerId/simulate`, ({ params, body }) => {
      const o = tenantOffer(params.tenantId, params.offerId)
      requireFields(body, ['origin', 'destination', 'weightKg'])
      const day = body.pickupDate && body.pickupDate > today() ? body.pickupDate : today()
      const { price, reason } = priceOffer(o, M.rateCards, zonesOf(db, o.tenantId), body.origin, body.destination, body, day)
      if (!price) {
        businessRule(reason, {
          OUT_OF_ZONE: 'Trajet hors de vos zones de couverture',
          LIMITS_EXCEEDED: "Colis hors des limites de l'offre (poids ou longueur)",
          INTERNATIONAL_NOT_OFFERED: 'Offre nationale : trajet international impossible',
        }[reason] ?? 'Aucune grille ne couvre ce trajet et ce poids à cette date')
      }
      return price
    }, { roles: MANAGERS }],

    // ===== Estimation publique (fiche transporteur) =====================================================
    ['get', '/api/v1/public/marketplace/carriers/:carrierId/estimate', ({ params, query }) => {
      const w = Number(query.weightKg)
      if (!(w > 0) || w > 50000) businessRule('INVALID_WEIGHT', 'Poids invalide')
      if (!query.originCity?.trim() || !query.destinationCity?.trim()) businessRule('INVALID_PLACE', 'Ville ou pays invalide')
      const offers = M.offers.filter((o) => o.carrierId === params.carrierId && bookable(o))
      const place = (city, country) => ({ city, region: null, postalCode: null, countryCode: country || 'MA' })
      return offers.map((o) => estimate(db, o, place(query.originCity, query.originCountry), place(query.destinationCity, query.destinationCountry),
        { weightKg: w, lengthCm: positive(query.lengthCm), widthCm: positive(query.widthCm), heightCm: positive(query.heightCm) })).sort(byPrice)
    }, { public: true }],

    // ===== Réservation par le client professionnel (BookingController) ==================================
    ['get', `${ORG}/shipment-requests/:requestId/offers`, ({ userId, params }) => {
      const c = member(userId)
      const r = orgRequest(c, params.requestId) ?? notFound("Demande d'expédition")
      if (r.status !== 'READY') fail(409, 'REQUEST_NOT_READY', 'Cette demande est déjà réservée ou annulée')
      const from = origin(c)
      return M.offers.filter(bookable).map((o) => {
        const e = estimate(db, o, from, destination(r), parcel(r))
        const problem = e.price ? incompatibility(r, o) : null
        return problem ? { ...e, price: null, unavailableReason: problem } : e
      }).sort(byPrice)
    }],
    ['post', `${ORG}/bookings`, ({ userId, body }) => {
      const c = member(userId)
      requireFields(body, ['requestIds', 'offerId', 'pickupMode'])
      if (body.requestIds.length > 100) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { requestIds: '100 demandes au plus' } })
      const o = M.offers.find((x) => x.id === body.offerId && bookable(x)) ?? notFound('Offre indisponible')
      if (!['HOME_PICKUP', 'AGENCY_DROPOFF', 'RELAY_DROPOFF'].includes(body.pickupMode)) businessRule('INVALID_PICKUP_MODE', 'Mode de remise invalide')
      if ((body.pickupMode === 'HOME_PICKUP' && !o.homePickup) || (body.pickupMode === 'RELAY_DROPOFF' && !o.relayDropoff)) {
        businessRule('PICKUP_MODE_NOT_OFFERED', "Ce mode de remise n'est pas proposé par l'offre")
      }
      if (!!body.pickupSlotStart !== !!body.pickupSlotEnd) businessRule('INVALID_PICKUP_SLOT', 'Créneau de collecte incomplet')
      if (body.pickupSlotStart && (body.pickupSlotEnd <= body.pickupSlotStart || body.pickupSlotStart < nowIso())) {
        businessRule('INVALID_PICKUP_SLOT', 'Créneau de collecte invalide ou passé')
      }
      // Tout ou rien, comme la transaction du backend : on vérifie toutes les demandes avant d'écrire.
      const ids = [...new Set(body.requestIds)].sort()
      const list = ids.map((id) => orgRequest(c, id) ?? notFound("Demande d'expédition"))
      const notReady = list.find((r) => r.status !== 'READY')
      if (notReady) fail(409, 'REQUEST_NOT_READY', `La demande ${notReady.orderReference} est déjà réservée ou annulée`)
      const from = origin(c)
      const pickupDate = body.pickupSlotStart ? body.pickupSlotStart.slice(0, 10) : null
      const priced = list.map((r) => {
        const problem = incompatibility(r, o)
        if (problem) businessRule(problem, `Demande ${r.orderReference} : offre incompatible (${problem})`)
        const { price, reason } = priceOffer(o, M.rateCards, zonesOf(db, o.tenantId), from, destination(r), parcel(r, !!body.insured, pickupDate))
        if (!price) businessRule(reason, `L'offre « ${o.name} » ne peut pas transporter ce colis vers ${r.city}`)
        return [r, price]
      })
      if (o.tenantId === db.profile.tenantId && db.usageCounters.SHIPMENTS + list.length > db.quotas.SHIPMENTS) {
        fail(403, 'QUOTA_EXCEEDED', 'Quota du transporteur atteint', { metric: 'SHIPMENTS', limit: db.quotas.SHIPMENTS })
      }
      const now = new Date()
      const created = priced.map(([r, price]) => {
        const b = createBooking(c, r, o, body, price, now)
        M.bookings.unshift(b)
        Object.assign(r, { status: 'BOOKED', bookingId: b.id, version: r.version + 1 })
        return b
      })
      if (o.tenantId === db.profile.tenantId) db.usageCounters.SHIPMENTS += created.length
      audit(userId, 'BOOKINGS_CREATED', 'SERVICE_OFFER', o.id, `${created.length} réservation(s)`)
      return created.map(customerView)
    }, { status: 201 }],
    ['get', `${ORG}/bookings`, ({ userId, query }) => {
      const c = member(userId)
      expireOverdue()
      return page(M.bookings.filter((b) => b.organizationId === c.organizationId && (!query.status || b.status === query.status)).map(customerView), query)
    }],
    ['get', `${ORG}/bookings/:bookingId`, ({ userId, params }) => {
      const c = member(userId)
      return customerView(M.bookings.find((b) => b.id === params.bookingId && b.organizationId === c.organizationId) ?? notFound('Réservation'))
    }],
    ['get', `${ORG}/bookings/:bookingId/shipment-status`, ({ userId, params }) => {
      const c = member(userId)
      const b = M.bookings.find(x => x.id === params.bookingId && x.organizationId === c.organizationId) ?? notFound('Reservation')
      return { bookingId: b.id, shipmentStatus: b.trackingNumber ? (b.shipmentStatus ?? 'CREATED') : null }
    }],
    ['get', `${ORG}/bookings/:bookingId/label`, ({ userId, params }) => {
      if (!B.customers.some(c => c.userId === userId)) notFound('Client')
      const c = member(userId)
      const b = M.bookings.find((x) => x.id === params.bookingId && x.organizationId === c.organizationId) ?? notFound('Réservation')
      if (!pickupSupported(b) || !b.trackingNumber || b.shipmentStatus === 'CANCELLED') fail(409, 'LABEL_UNAVAILABLE', 'Étiquette indisponible')
      const pdf = mockParcelLabel(b.trackingNumber)
      if ((b.shipmentStatus ?? 'CREATED') === 'CREATED') {
        b.shipmentStatus = 'READY_FOR_PICKUP'
          b.shipmentUpdatedAt = new Date().toISOString()
        b.shipmentVersion = (b.shipmentVersion ?? 0) + 1
      }
      return pdf
    }],
    ['post', `${ORG}/bookings/:bookingId/cancel`, ({ userId, params, query }) => {
      const c = member(userId)
      const b = M.bookings.find((x) => x.id === params.bookingId && x.organizationId === c.organizationId) ?? notFound('Réservation')
      version(b, query.version)
      if (b.status === 'CONFIRMED') fail(409, 'BOOKING_ALREADY_CONFIRMED', "Réservation déjà confirmée : contactez le transporteur pour l'annuler")
      if (!PENDING.includes(b.status)) fail(409, 'INVALID_TRANSITION', `Transition interdite : ${b.status} -> CANCELLED`)
      release(b, 'CANCELLED', 'CUSTOMER_CANCELLED')
      audit(userId, 'BOOKING_CANCELLED', 'BOOKING', b.id)
      return customerView(b)
    }],

    // ===== File des demandes du transporteur (US-COM-08, CarrierBookingController) ====================
    ['get', `${T}/pickup-planning`, ({ params, query, me }) => {
      if ([query.page, query.size].some((value) => value != null && !/^-?\d+$/.test(String(value)))) {
        fail(400, 'MALFORMED_REQUEST', 'Pagination invalide')
      }
      const { from, to, agencyId, status, offer, zone } = query
      const unassigned = String(query.unassigned ?? 'false') === 'true'
      const validDate = (value) => !value || (/^\d{4}-\d{2}-\d{2}$/.test(value)
        && !Number.isNaN(Date.parse(value)) && new Date(value).toISOString().slice(0, 10) === value
        && !value.startsWith('0000'))
      const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
      if ((status && !['CREATED', 'READY_FOR_PICKUP'].includes(status)) || !validDate(from) || !validDate(to)
        || (from && to && from > to) || (agencyId && !uuid.test(agencyId))
        || (agencyId && unassigned) || !['true', 'false'].includes(String(query.unassigned ?? 'false'))
        || String(offer ?? '').length > 200 || String(zone ?? '').length > 200) {
        fail(400, 'VALIDATION_ERROR', 'Filtres invalides')
      }
      const scope = me.role === 'DISPATCHER' ? me.agencyId : null
      if (agencyId && ((scope && scope !== agencyId) || !db.agencies.some((a) => a.id === agencyId))) notFound('Agence')
      const localDate = (iso) => {
        const parts = new Intl.DateTimeFormat('en-CA', { timeZone: db.tenant.timezone, year: 'numeric', month: '2-digit', day: '2-digit' })
          .formatToParts(new Date(iso))
        const part = (type) => parts.find((p) => p.type === type).value
        return `${part('year')}-${part('month')}-${part('day')}`
      }
      const matches = (value, search) => !search || String(value ?? '').toLowerCase().includes(String(search).trim().toLowerCase())
      const list = M.bookings.filter((b) => b.tenantId === params.tenantId && pickupEligible(b))
        .filter((b) => !scope || b.agencyId === scope)
        .filter((b) => (!agencyId || b.agencyId === agencyId) && (!unassigned || !b.agencyId)
          && (!status || (b.shipmentStatus ?? 'CREATED') === status) && matches(b.originCity, zone) && matches(b.offerName, offer)
          && (!from || localDate(b.pickupSlotStart ?? b.confirmedAt) >= from)
          && (!to || localDate(b.pickupSlotStart ?? b.confirmedAt) <= to))
        .sort((a, b) => Number(b.serviceType === 'EXPRESS') - Number(a.serviceType === 'EXPRESS')
            || a.confirmedAt.localeCompare(b.confirmedAt) || a.shipmentId.localeCompare(b.shipmentId))
        .map((b) => ({
          shipmentId: b.shipmentId, parcelId: b.parcelId, trackingNumber: b.trackingNumber,
          barcode: `${b.trackingNumber}-1`, status: b.shipmentStatus ?? 'CREATED', agencyId: b.agencyId ?? null, offerId: b.offerId,
          offerName: b.offerName, serviceType: b.serviceType, originCity: b.originCity, destinationCity: b.destinationCity,
          originAddressId: b.originAddressId, destinationAddressId: b.destinationAddressId,
          weightKg: b.weightKg, pickupSlotStart: b.pickupSlotStart, pickupSlotEnd: b.pickupSlotEnd, createdAt: b.confirmedAt,
          version: b.shipmentVersion ?? 0,
        }))
      return page(list, { page: Math.max(0, Number(query.page ?? 0)), size: Math.max(1, Math.min(100, Number(query.size ?? 20))) })
    }, { roles: ['DISPATCHER'] }],
    ['post', `${T}/pickup-planning/:shipmentId/assign-agency`, ({ params, body, me, userId }) => {
      const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
      if (!uuid.test(body.agencyId ?? '') || !Number.isSafeInteger(body.version) || body.version < 0) {
        fail(400, 'VALIDATION_ERROR', 'Agence et version obligatoires')
      }
      if (me.role === 'DISPATCHER' && me.agencyId) notFound('Expédition')
      if (!db.agencies.some((agency) => agency.id === body.agencyId && agency.status === 'ACTIVE')) notFound('Agence active')
      const b = M.bookings.find((booking) => booking.tenantId === params.tenantId && booking.shipmentId === params.shipmentId)
        ?? notFound('Expédition')
      if (body.version !== (b.shipmentVersion ?? 0)) fail(409, 'STALE_VERSION', 'Version périmée')
      if (b.agencyId || !pickupEligible(b)) fail(409, 'PICKUP_NOT_ASSIGNABLE', 'Expédition indisponible pour le rattachement')
      b.agencyId = body.agencyId
      b.shipmentVersion = (b.shipmentVersion ?? 0) + 1
      audit(userId, 'SHIPMENT_AGENCY_ASSIGNED', 'SHIPMENT', b.shipmentId, JSON.stringify({ agencyId: b.agencyId }))
      return { shipmentId: b.shipmentId, agencyId: b.agencyId, version: b.shipmentVersion }
    }, { roles: ['DISPATCHER'] }],
    ['post', `${T}/pickup-planning/:shipmentId/plan`, ({ params, body, me, userId }) => {
      const validDate = /^\d{4}-\d{2}-\d{2}$/.test(body.scheduledDate ?? '') &&
        !Number.isNaN(Date.parse(body.scheduledDate)) && new Date(body.scheduledDate).toISOString().slice(0, 10) === body.scheduledDate
      const validWindow = (!body.windowStart && !body.windowEnd) ||
        (body.windowStart && body.windowEnd && Date.parse(body.windowEnd) > Date.parse(body.windowStart))
      if (!validDate || !validWindow || !Number.isSafeInteger(body.version) || body.version < 0) {
        fail(400, 'VALIDATION_ERROR', 'Date, version ou créneau invalides')
      }
      const b = M.bookings.find((x) => x.tenantId === params.tenantId && x.shipmentId === params.shipmentId) ?? notFound('Expédition')
      if (me.role === 'DISPATCHER' && me.agencyId && me.agencyId !== b.agencyId) notFound('Expédition')
      if (body.version !== (b.shipmentVersion ?? 0)) fail(409, 'STALE_VERSION', 'Version périmée')
      if (activePickup(b)) fail(409, 'PICKUP_ALREADY_PLANNED', 'Une mission de collecte est déjà active')
      if (!b.agencyId || !pickupEligible(b)) fail(409, 'PICKUP_NOT_PLANNABLE', 'Collecte indisponible')
      if (!db.agencies.some(a => a.id === b.agencyId && a.status === 'ACTIVE')) notFound('Agence active')
      if (!b.transportLegId) {
        b.transportLegId = crypto.randomUUID()
        b.legStatus = 'PLANNED'
        b.legPlannedDeparture = body.windowStart ?? null
        b.legPlannedArrival = body.windowEnd ?? null
        b.shipmentVersion = (b.shipmentVersion ?? 0) + 1
      }
      const mission = {
        id: crypto.randomUUID(), type: 'PICKUP', status: 'PLANNED', label: b.trackingNumber,
        agencyId: b.agencyId, scheduledDate: body.scheduledDate, windowStart: body.windowStart ?? null,
        windowEnd: body.windowEnd ?? null, routeOrder: null, transportLegId: b.transportLegId,
        parcelCount: 1, parcelIds: [b.parcelId], failureReason: null, cancelReason: null,
        assignment: null, history: [], createdAt: nowIso(), updatedAt: nowIso(), version: 0,
      }
      db.missions.push(mission)
      audit(userId, 'MISSION_CREATED', 'MISSION', mission.id, mission.label)
      return mission
    }, { roles: ['DISPATCHER'], status: 201 }],
    ['get', `${T}/bookings`, ({ params, query }) => {
      expireOverdue()
      const list = M.bookings.filter((b) => b.tenantId === params.tenantId && (!query.status || b.status === query.status))
      const sorted = query.status === 'PENDING_ACCEPTANCE'
        ? [...list].sort((a, b) => a.acceptanceDueAt.localeCompare(b.acceptanceDueAt))
        : [...list].sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      return page(sorted.map(carrierView), query)
    }, { roles: MANAGERS }],
    ['get', `${T}/bookings/:bookingId`, ({ params }) =>
      carrierView(M.bookings.find((b) => b.id === params.bookingId && b.tenantId === params.tenantId) ?? notFound('Réservation')), { roles: MANAGERS }],
    ['post', `${T}/bookings/accept`, ({ params, body, userId }) => {
      requireFields(body, ['bookingIds'])
      if (body.bookingIds.length > 50) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { bookingIds: '50 réservations au plus' } })
      const list = [...new Set(body.bookingIds)].sort().map((id) => M.bookings.find((b) => b.id === id && b.tenantId === params.tenantId) ?? notFound('Réservation'))
      const bad = list.find((b) => b.status !== 'PENDING_ACCEPTANCE')
      if (bad) fail(409, 'INVALID_TRANSITION', `Transition interdite : ${bad.status} -> CONFIRMED (${bad.reference})`)
      const now = nowIso()
      for (const b of list) Object.assign(b, { status: 'CONFIRMED', confirmedAt: now, trackingNumber: tracking(), acceptanceDueAt: null, version: b.version + 1 })
      audit(userId, 'BOOKINGS_ACCEPTED', 'BOOKING', null, `${list.length}`)
      return list.map(carrierView)
    }, { roles: MANAGERS }],
    ['post', `${T}/bookings/:bookingId/accept`, ({ params, query, userId }) => {
      const b = M.bookings.find((x) => x.id === params.bookingId && x.tenantId === params.tenantId) ?? notFound('Réservation')
      version(b, query.version)
      if (b.status !== 'PENDING_ACCEPTANCE') fail(409, 'INVALID_TRANSITION', `Transition interdite : ${b.status} -> CONFIRMED`)
      Object.assign(b, { status: 'CONFIRMED', confirmedAt: nowIso(), trackingNumber: tracking(), acceptanceDueAt: null, version: b.version + 1 })
      audit(userId, 'BOOKING_ACCEPTED', 'BOOKING', b.id)
      return carrierView(b)
    }, { roles: MANAGERS }],
    ['post', `${T}/bookings/:bookingId/reject`, ({ params, body, userId }) => {
      const b = M.bookings.find((x) => x.id === params.bookingId && x.tenantId === params.tenantId) ?? notFound('Réservation')
      requireFields(body, ['reason'])
      version(b, body.version)
      const code = norm(body.reason).toUpperCase()
      if (!REJECTION_REASONS.includes(code)) businessRule('INVALID_REJECTION_REASON', 'Motif de refus invalide')
      const comment = body.comment?.trim() || null
      if (code === 'OTHER' && !comment) businessRule('REASON_REQUIRED', 'Précisez le motif du refus')
      if (b.status !== 'PENDING_ACCEPTANCE') fail(409, 'INVALID_TRANSITION', `Transition interdite : ${b.status} -> REJECTED`)
      release(b, 'REJECTED', comment ? `${code} : ${comment}` : code)
      audit(userId, 'BOOKING_REJECTED', 'BOOKING', b.id, code)
      return carrierView(b)
    }, { roles: MANAGERS }],
  ]
}
