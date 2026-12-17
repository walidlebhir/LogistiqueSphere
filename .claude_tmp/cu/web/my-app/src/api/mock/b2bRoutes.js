/**
 * Routes simulées de l'espace client professionnel (module customer du backend) : mêmes chemins,
 * DTO et codes d'erreur que B2bOrganizationController / CustomerController. Les contrôles d'accès
 * serveur sont reproduits : client professionnel (BUSINESS_ACCOUNT_REQUIRED), membre actif
 * (MEMBERSHIP_REVOKED), propriétaire (OWNER_REQUIRED), dernier propriétaire (LAST_OWNER).
 */
const ORG = '/api/v1/customers/me/organization'
const TEMPLATE_COLUMNS = ['reference_commande', 'destinataire', 'telephone', 'adresse', 'ville', 'code_postal', 'pays', 'poids_kg',
  'longueur_cm', 'largeur_cm', 'hauteur_cm', 'contenu', 'valeur_declaree', 'montant_cod', 'devise']
const REQUIRED = ['reference_commande', 'destinataire', 'telephone', 'adresse', 'ville', 'poids_kg', 'contenu']
const SCOPES = ['quotes:read', 'bookings:write', 'tracking:read']
const PHONE = /^[+0-9 ().-]{6,30}$/

/** Lecture CSV simplifiée (séparateur « ; » ou « , », guillemets). Suffisant pour la démonstration. */
function parseCsv(content) {
  const lines = String(content).replace(/^﻿/, '').split(/\r?\n/).filter((l) => l.trim())
  if (!lines.length) return null
  const sep = (lines[0].match(/;/g)?.length ?? 0) >= (lines[0].match(/,/g)?.length ?? 0) ? ';' : ','
  const split = (line) => {
    const out = []
    let cur = ''
    let quoted = false
    for (let i = 0; i < line.length; i++) {
      const c = line[i]
      if (c === '"') {
        if (quoted && line[i + 1] === '"') { cur += '"'; i++ } else quoted = !quoted
      } else if (c === sep && !quoted) { out.push(cur.trim()); cur = '' } else cur += c
    }
    out.push(cur.trim())
    return out
  }
  const headers = split(lines[0]).map((h) => h.toLowerCase())
  return { headers, rows: lines.slice(1).map((l, i) => ({ line: i + 2, cells: Object.fromEntries(split(l).map((v, j) => [headers[j], v])) })) }
}
const num = (v) => (v == null || v === '' ? null : Number(String(v).replace(',', '.')))
/** Neutralise les formules (=, +, -, @) dans un CSV exporté (injection de formules). */
const esc = (v) => {
  let s = v == null ? '' : String(v)
  if (/^[=+\-@]/.test(s)) s = `'${s}`
  return /[;"\n]/.test(s) ? `"${s.replaceAll('"', '""')}"` : s
}

export function b2bRoutes(h) {
  const { db, fail, notFound, businessRule, requireFields, page, audit, nowIso } = h
  const B = db.b2b
  const userOf = (userId) => db.users.find((u) => u.id === userId)
  const memberView = (c) => {
    const u = userOf(c.userId)
    return { customerId: c.customerId, userId: c.userId, email: u.email, firstName: u.firstName, lastName: u.lastName,
      organizationRole: c.organizationRole, accountStatus: u.status, membershipStatus: c.membershipStatus, removedAt: c.removedAt }
  }
  const orgOf = (c) => B.organizations.find((o) => o.id === c.organizationId)
  const profile = (c) => {
    const u = userOf(c.userId)
    return { customerId: c.customerId, userId: c.userId, email: u.email, firstName: u.firstName, lastName: u.lastName, type: 'BUSINESS',
      organizationRole: c.organizationRole, marketingConsent: false, organization: orgOf(c), membershipStatus: c.membershipStatus }
  }
  const customerOf = (userId) => B.customers.find((c) => c.userId === userId)
  /** OrganizationAccess.requireBusinessMember : profil client pro et membre actif. */
  const member = (userId) => {
    const c = customerOf(userId)
    if (!c) fail(403, 'BUSINESS_ACCOUNT_REQUIRED', 'Réservé aux clients professionnels')
    if (c.membershipStatus !== 'ACTIVE') fail(403, 'MEMBERSHIP_REVOKED', "Vous ne faites plus partie de l'organisation")
    return c
  }
  const owner = (userId) => {
    const c = member(userId)
    if (c.organizationRole !== 'OWNER') fail(403, 'OWNER_REQUIRED', 'Action réservée au propriétaire du compte')
    return c
  }
  const orgRequests = (c) => B.requests.filter((r) => (r.organizationId ?? c.organizationId) === c.organizationId)
  const inPeriod = (query) => {
    const from = query.from ?? new Date(Date.now() - 29 * 86_400_000).toLocaleDateString('sv-SE')
    const to = query.to ?? new Date().toLocaleDateString('sv-SE')
    if (from > to) businessRule('INVALID_PERIOD', 'Période invalide')
    return { from, to, test: (iso) => { const d = new Date(iso).toLocaleDateString('sv-SE'); return d >= from && d <= to } }
  }
  const keyView = (k) => ({ ...k, status: k.revokedAt ? 'REVOKED' : k.expiresAt && new Date(k.expiresAt) < new Date() ? 'EXPIRED' : 'ACTIVE' })
  const sumByCurrency = (list, field) => {
    const m = {}
    for (const r of list) if (r[field]) {
      m[r.currency] ??= { currency: r.currency, amount: 0, count: 0 }
      m[r.currency].amount += Number(r[field])
      m[r.currency].count++
    }
    return Object.values(m)
  }

  return [
    // ----- Inscription et profil ----------------------------------------------------------
    ['post', '/api/v1/customers/register/business', ({ body }) => {
      requireFields(body, ['legalName', 'taxId'])
      requireFields(body.owner ?? {}, ['email', 'password', 'firstName', 'lastName'])
      requireFields(body.billingAddress ?? {}, ['line1', 'city', 'countryCode'])
      const email = body.owner.email.toLowerCase()
      if (db.users.some((u) => u.email === email)) fail(409, 'CONFLICT', 'Un compte existe déjà avec cet email')
      const user = { id: crypto.randomUUID(), email, firstName: body.owner.firstName, lastName: body.owner.lastName, phone: body.owner.phone ?? null,
        locale: body.owner.locale ?? 'fr', status: 'ACTIVE', password: body.owner.password }
      db.users.push(user)
      const billingAddress = { id: crypto.randomUUID(), label: null, line2: null, region: null, postalCode: null, latitude: null, longitude: null, favorite: false, ...body.billingAddress }
      const org = { id: crypto.randomUUID(), legalName: body.legalName, taxId: body.taxId, billingEmail: body.billingEmail ?? null,
        billingAddressId: billingAddress.id, businessType: body.businessType ?? 'COMPANY', billingAddress }
      B.organizations.push(org)
      const c = { customerId: crypto.randomUUID(), userId: user.id, organizationId: org.id, organizationRole: 'OWNER', membershipStatus: 'ACTIVE', removedAt: null }
      B.customers.push(c)
      return { customerId: c.customerId, userId: user.id, organizationId: org.id }
    }, { public: true, status: 201 }],
    ['get', '/api/v1/customers/me', ({ userId }) => {
      const c = customerOf(userId)
      return c ? profile(c) : notFound('Profil client')
    }],

    // ----- Organisation et membres (US-B2B-01 / 02) ----------------------------------------
    ['get', ORG, ({ userId }) => orgOf(member(userId))],
    ['put', ORG, ({ userId, body }) => {
      const c = owner(userId)
      requireFields(body, ['legalName', 'taxId'])
      const org = orgOf(c)
      Object.assign(org, { legalName: body.legalName, taxId: body.taxId, billingEmail: body.billingEmail ?? null, businessType: body.businessType ?? org.businessType })
      if (body.billingAddress) {
        org.billingAddress = { ...org.billingAddress, ...body.billingAddress, id: crypto.randomUUID() }
        org.billingAddressId = org.billingAddress.id
      }
      audit(userId, 'ORGANIZATION_UPDATED', 'CUSTOMER_ORGANIZATION', org.id)
      return profile(c)
    }],
    ['get', `${ORG}/members`, ({ userId }) => B.customers.filter((x) => x.organizationId === member(userId).organizationId).map(memberView)],
    ['post', `${ORG}/members`, ({ userId, body }) => {
      const c = owner(userId)
      requireFields(body, ['email'])
      const email = body.email.toLowerCase()
      let u = db.users.find((x) => x.email === email)
      const existing = u && customerOf(u.id)
      if (existing) {
        if (existing.organizationId !== c.organizationId) fail(409, 'CUSTOMER_PROFILE_EXISTS', 'Ce compte a déjà un profil client')
        if (existing.membershipStatus === 'ACTIVE') fail(409, 'ALREADY_MEMBER', 'Cette personne est déjà membre')
        Object.assign(existing, { membershipStatus: 'ACTIVE', removedAt: null, organizationRole: 'MEMBER' })
        return memberView(existing)
      }
      if (!u) {
        u = { id: crypto.randomUUID(), email, firstName: null, lastName: null, phone: null, locale: body.locale ?? 'fr', status: 'INVITED' }
        db.users.push(u)
      }
      const m = { customerId: crypto.randomUUID(), userId: u.id, organizationId: c.organizationId, organizationRole: 'MEMBER', membershipStatus: 'ACTIVE', removedAt: null }
      B.customers.push(m)
      audit(userId, 'ORGANIZATION_MEMBER_INVITED', 'CUSTOMER', m.customerId, email)
      return memberView(m)
    }, { status: 201 }],
    ['put', `${ORG}/members/:memberId/role`, ({ userId, params, body }) => {
      const c = owner(userId)
      requireFields(body, ['role'])
      const m = B.customers.find((x) => x.customerId === params.memberId && x.organizationId === c.organizationId) ?? notFound('Membre')
      if (m.membershipStatus !== 'ACTIVE') fail(409, 'MEMBER_REMOVED', 'Membre retiré')
      const owners = B.customers.filter((x) => x.organizationId === c.organizationId && x.organizationRole === 'OWNER' && x.membershipStatus === 'ACTIVE')
      if (m.organizationRole === 'OWNER' && body.role !== 'OWNER' && owners.length <= 1) businessRule('LAST_OWNER', "L'organisation doit garder au moins un propriétaire")
      m.organizationRole = body.role
      return memberView(m)
    }],
    ['delete', `${ORG}/members/:memberId`, ({ userId, params }) => {
      const c = owner(userId)
      const m = B.customers.find((x) => x.customerId === params.memberId && x.organizationId === c.organizationId) ?? notFound('Membre')
      const owners = B.customers.filter((x) => x.organizationId === c.organizationId && x.organizationRole === 'OWNER' && x.membershipStatus === 'ACTIVE')
      if (m.organizationRole === 'OWNER' && owners.length <= 1) businessRule('LAST_OWNER', "L'organisation doit garder au moins un propriétaire")
      Object.assign(m, { membershipStatus: 'REMOVED', removedAt: nowIso() })
      return memberView(m)
    }],

    // ----- Destinataires (US-B2B-03) -------------------------------------------------------
    ['get', `${ORG}/recipients`, ({ userId, query }) => {
      member(userId)
      const q = String(query.search ?? '').toLowerCase()
      const list = B.recipients.filter((r) => !r.archivedAt && (!q || [r.contactName, r.contactPhone, r.city].some((v) => v?.toLowerCase().includes(q))))
      return page(list, query)
    }],
    ['post', `${ORG}/recipients`, ({ userId, body }) => {
      member(userId)
      requireFields(body, ['contactName', 'contactPhone', 'line1', 'city', 'countryCode'])
      const key = (r) => `${r.contactName}|${r.contactPhone}|${r.line1}|${r.city}`.toLowerCase().replace(/\s+/g, '')
      if (B.recipients.some((r) => !r.archivedAt && key(r) === key(body))) fail(409, 'DUPLICATE_RECIPIENT', 'Ce destinataire existe déjà')
      const r = { id: crypto.randomUUID(), label: null, line2: null, region: null, postalCode: null, latitude: null, longitude: null, favorite: false, archivedAt: null, ...body }
      B.recipients.unshift(r)
      return r
    }, { status: 201 }],
    ['post', `${ORG}/recipients/import`, ({ userId, body }) => {
      member(userId)
      const csv = parseCsv(body.content)
      if (!csv || !csv.rows.length) businessRule('CSV_EMPTY', 'Fichier vide')
      const report = { totalRows: csv.rows.length, created: 0, duplicates: 0, errors: [] }
      for (const { line, cells } of csv.rows) {
        const name = cells.nom ?? cells.destinataire ?? cells.name
        const phone = cells.telephone ?? cells.phone
        const line1 = cells.adresse ?? cells.address
        const city = cells.ville ?? cells.city
        const missing = [['nom', name], ['telephone', phone], ['adresse', line1], ['ville', city]].find(([, v]) => !v)
        if (missing) { report.errors.push({ line, column: missing[0], reason: 'obligatoire' }); continue }
        if (!PHONE.test(phone)) { report.errors.push({ line, column: 'telephone', reason: 'numéro invalide' }); continue }
        if (B.recipients.some((r) => !r.archivedAt && r.contactName === name && r.contactPhone === phone && r.line1 === line1)) { report.duplicates++; continue }
        B.recipients.unshift({ id: crypto.randomUUID(), label: cells.libelle || null, contactName: name, contactPhone: phone, line1, line2: cells.complement || null,
          city, region: null, postalCode: cells.code_postal || null, countryCode: (cells.pays || 'MA').toUpperCase(), latitude: null, longitude: null, favorite: false, archivedAt: null })
        report.created++
      }
      return report
    }],
    ['delete', `${ORG}/recipients/:recipientId`, ({ userId, params }) => {
      member(userId)
      const r = B.recipients.find((x) => x.id === params.recipientId && !x.archivedAt) ?? notFound('Destinataire')
      r.archivedAt = nowIso()
      return null
    }, { status: 204 }],

    // ----- Import d'expéditions (US-B2B-04) -------------------------------------------------
    ['get', `${ORG}/shipment-imports/template`, ({ userId }) => {
      member(userId)
      return `${TEMPLATE_COLUMNS.join(';')}\r\nCMD-0001;Amina El Fassi;+212 661 23 45 67;12 bd Zerktouni;Casablanca;20000;MA;2,5;30;20;15;Vêtements;450,00;450,00;MAD\r\n`
    }],
    ['post', `${ORG}/shipment-imports`, ({ userId, body }) => {
      const c = member(userId)
      requireFields(body, ['content', 'carrierStrategy'])
      if (body.carrierStrategy === 'FIXED_CARRIER' && body.carrierTenantId !== db.profile.tenantId) businessRule('CARRIER_NOT_AVAILABLE', 'Transporteur indisponible')
      if (body.carrierStrategy === 'CHEAPEST' && body.carrierTenantId) businessRule('CARRIER_SELECTION_INVALID', 'Pas de transporteur avec la stratégie « moins cher »')
      const csv = parseCsv(body.content)
      if (!csv || !csv.rows.length) businessRule('CSV_EMPTY', 'Fichier vide')
      const missing = REQUIRED.filter((col) => !csv.headers.includes(col))
      if (missing.length) businessRule('CSV_COLUMN_MISSING', `Colonnes obligatoires absentes : ${missing.join(', ')}`)
      if (csv.rows.length > 5000) businessRule('CSV_TOO_MANY_ROWS', '5000 lignes maximum')
      const batch = { id: crypto.randomUUID(), source: 'CSV', fileName: body.fileName ?? null, carrierStrategy: body.carrierStrategy,
        carrierTenantId: body.carrierTenantId ?? null, totalRows: csv.rows.length, createdRows: 0, duplicateRows: 0, errorRows: 0, errors: [], createdAt: nowIso() }
      const seen = new Set(orgRequests(c).map((r) => r.orderReference))
      for (const { line, cells } of csv.rows) {
        const errs = REQUIRED.filter((col) => !cells[col]).map((col) => ({ line, column: col, reason: 'obligatoire' }))
        if (cells.telephone && !PHONE.test(cells.telephone)) errs.push({ line, column: 'telephone', reason: 'numéro invalide' })
        const weight = num(cells.poids_kg)
        if (cells.poids_kg && !(weight > 0)) errs.push({ line, column: 'poids_kg', reason: 'doit être supérieur à 0' })
        if (errs.length) { batch.errors.push(...errs); batch.errorRows++; continue }
        if (seen.has(cells.reference_commande)) { batch.duplicateRows++; continue }
        seen.add(cells.reference_commande)
        B.requests.unshift({ id: crypto.randomUUID(), batchId: batch.id, source: 'CSV', orderReference: cells.reference_commande, recipientName: cells.destinataire,
          recipientPhone: cells.telephone, addressLine1: cells.adresse, city: cells.ville, postalCode: cells.code_postal || null, countryCode: (cells.pays || 'MA').toUpperCase(),
          weightKg: weight, lengthCm: num(cells.longueur_cm), widthCm: num(cells.largeur_cm), heightCm: num(cells.hauteur_cm), contents: cells.contenu,
          declaredValue: num(cells.valeur_declaree), codAmount: num(cells.montant_cod), currency: (cells.devise || 'MAD').toUpperCase(),
          carrierStrategy: batch.carrierStrategy, carrierTenantId: batch.carrierTenantId, status: 'READY', bookingId: null, createdAt: nowIso(), version: 0 })
        batch.createdRows++
      }
      batch.status = batch.createdRows + batch.duplicateRows === 0 ? 'REJECTED' : batch.errorRows ? 'PARTIALLY_VALIDATED' : 'VALIDATED'
      B.batches.unshift(batch)
      audit(userId, 'SHIPMENT_IMPORT', 'SHIPMENT_IMPORT_BATCH', batch.id, `${batch.createdRows}/${batch.totalRows}`)
      return batch
    }, { status: 201 }],
    ['get', `${ORG}/shipment-imports`, ({ userId, query }) => (member(userId), page(B.batches, query))],
    ['get', `${ORG}/shipment-imports/:batchId/errors.csv`, ({ userId, params }) => {
      member(userId)
      const b = B.batches.find((x) => x.id === params.batchId) ?? notFound('Lot')
      return ['ligne;colonne;raison', ...b.errors.map((e) => [e.line, e.column, e.reason].map(esc).join(';'))].join('\r\n') + '\r\n'
    }],
    ['get', `${ORG}/shipment-imports/:batchId`, ({ userId, params }) => (member(userId), B.batches.find((x) => x.id === params.batchId) ?? notFound('Lot'))],
    ['get', `${ORG}/shipment-requests`, ({ userId, query }) => {
      const c = member(userId)
      const q = String(query.search ?? '').toLowerCase()
      const list = orgRequests(c).filter((r) => (!query.status || r.status === query.status) && (!query.batchId || r.batchId === query.batchId)
        && (!q || [r.orderReference, r.recipientName, r.city].some((v) => v?.toLowerCase().includes(q))))
      return page(list, query)
    }],
    ['post', `${ORG}/shipment-requests`, ({ userId, body }) => {
      // Expédition unitaire (un seul colis, canal MANUAL) : mêmes contrôles que ManualShipmentService.
      const c = member(userId)
      requireFields(body, ['recipientName', 'recipientPhone', 'addressLine1', 'city', 'countryCode', 'weightKg', 'contents'])
      if (!PHONE.test(body.recipientPhone)) businessRule('INVALID_PHONE', 'Numéro de téléphone du destinataire invalide')
      if (!(Number(body.weightKg) > 0)) fail(400, 'VALIDATION_ERROR', 'Requête invalide', { errors: { weightKg: 'doit être supérieur à 0' } })
      if (body.carrierTenantId && body.carrierTenantId !== db.profile.tenantId) businessRule('CARRIER_NOT_AVAILABLE', 'Transporteur indisponible')
      const day = new Date().toISOString().slice(2, 10).replaceAll('-', '')
      const reference = body.orderReference?.trim() || `EXP-${day}-${crypto.randomUUID().slice(0, 6).toUpperCase()}`
      if (orgRequests(c).some((r) => r.orderReference === reference)) fail(409, 'DUPLICATE_ORDER_REFERENCE', 'Référence commande déjà utilisée')
      const r = { id: crypto.randomUUID(), batchId: null, source: 'MANUAL', orderReference: reference, recipientName: body.recipientName,
        recipientPhone: body.recipientPhone, addressLine1: body.addressLine1, city: body.city, postalCode: body.postalCode ?? null,
        countryCode: body.countryCode, weightKg: Number(body.weightKg), lengthCm: body.lengthCm ?? null, widthCm: body.widthCm ?? null,
        heightCm: body.heightCm ?? null, contents: body.contents, declaredValue: body.declaredValue ?? null, codAmount: body.codAmount ?? null,
        currency: body.currency ?? 'MAD', carrierStrategy: body.carrierTenantId ? 'FIXED_CARRIER' : 'CHEAPEST', carrierTenantId: body.carrierTenantId ?? null,
        status: 'READY', bookingId: null, createdAt: nowIso(), version: 0 }
      B.requests.unshift(r)
      if (body.saveRecipient && !B.recipients.some((x) => !x.archivedAt && x.contactName === r.recipientName && x.contactPhone === r.recipientPhone && x.line1 === r.addressLine1)) {
        B.recipients.unshift({ id: crypto.randomUUID(), label: null, contactName: r.recipientName, contactPhone: r.recipientPhone, line1: r.addressLine1, line2: null,
          city: r.city, region: null, postalCode: r.postalCode, countryCode: r.countryCode, latitude: null, longitude: null, favorite: false, archivedAt: null })
      }
      audit(userId, 'B2B_SHIPMENT_REQUEST_CREATED', 'SHIPMENT_REQUEST', r.id, reference)
      return r
    }, { status: 201 }],
    ['post', `${ORG}/shipment-requests/:requestId/cancel`, ({ userId, params, query }) => {
      const c = member(userId)
      const r = orgRequests(c).find((x) => x.id === params.requestId) ?? notFound("Demande d'expédition")
      if (query.version != null && Number(query.version) !== r.version) fail(409, 'STALE_VERSION', 'La demande a été modifiée entre-temps ; rechargez')
      if (r.status !== 'READY') fail(409, 'INVALID_TRANSITION', `Transition interdite : ${r.status} -> CANCELLED`)
      Object.assign(r, { status: 'CANCELLED', version: r.version + 1 })
      return r
    }],

    // ----- Tableau de bord, export et COD (US-B2B-08) ---------------------------------------
    ['get', `${ORG}/dashboard`, ({ userId, query }) => {
      const c = member(userId)
      const p = inPeriod(query)
      const list = orgRequests(c).filter((r) => p.test(r.createdAt))
      const count = (field) => list.reduce((m, r) => ({ ...m, [r[field]]: (m[r[field]] ?? 0) + 1 }), {})
      const perDay = []
      for (let d = new Date(p.from); d.toLocaleDateString('sv-SE') <= p.to; d = new Date(d.getTime() + 86_400_000)) {
        const day = d.toLocaleDateString('sv-SE')
        perDay.push({ date: day, count: list.filter((r) => new Date(r.createdAt).toLocaleDateString('sv-SE') === day).length })
      }
      const active = list.filter((r) => r.status !== 'CANCELLED')
      const batches = B.batches.filter((b) => p.test(b.createdAt))
      return { from: p.from, to: p.to, totalRequests: list.length, byStatus: count('status'), bySource: count('source'), perDay,
        codToCollect: sumByCurrency(active, 'codAmount'), declaredValue: sumByCurrency(active, 'declaredValue'),
        importBatches: batches.length, importErrors: batches.reduce((s, b) => s + b.errorRows, 0) }
    }],
    ['get', `${ORG}/dashboard/export.csv`, ({ userId, query }) => {
      const c = member(userId)
      const p = inPeriod(query)
      const cols = ['reference_commande', 'date', 'source', 'statut', 'destinataire', 'ville', 'poids_kg', 'montant_cod', 'devise']
      const rows = orgRequests(c).filter((r) => p.test(r.createdAt)).map((r) =>
        [r.orderReference, r.createdAt, r.source, r.status, r.recipientName, r.city, r.weightKg, r.codAmount ?? '', r.currency].map(esc).join(';'))
      audit(userId, 'B2B_EXPORT', 'CUSTOMER_ORGANIZATION', c.organizationId, `${rows.length} lignes`)
      return [cols.join(';'), ...rows].join('\r\n') + '\r\n'
    }],
    ['get', `${ORG}/cod`, ({ userId, query }) => {
      const c = member(userId)
      const p = inPeriod(query)
      return orgRequests(c).filter((r) => r.codAmount && p.test(r.createdAt)).map((r) => ({
        shipmentRequestId: r.id, orderReference: r.orderReference, recipientName: r.recipientName, city: r.city, amount: r.codAmount,
        currency: r.currency, requestStatus: r.status, codStatus: 'TO_COLLECT', bookingId: r.bookingId, createdAt: r.createdAt, remittedAt: null,
      }))
    }],

    // ----- Clés d'API (US-B2B-07, propriétaire) ----------------------------------------------
    ['get', `${ORG}/api-keys`, ({ userId }) => (owner(userId), B.apiKeys.map(keyView))],
    ['post', `${ORG}/api-keys`, ({ userId, body }) => {
      owner(userId)
      requireFields(body, ['name', 'scopes'])
      if (body.scopes.some((s) => !SCOPES.includes(s))) businessRule('API_SCOPE_UNKNOWN', 'Portée inconnue')
      if (body.expiresAt && new Date(body.expiresAt) <= new Date()) businessRule('API_KEY_EXPIRY_INVALID', "La date d'expiration doit être future")
      const hex = crypto.randomUUID().replaceAll('-', '')
      const k = { id: crypto.randomUUID(), name: body.name, keyPrefix: `lsk_${hex.slice(0, 8)}`, scopes: [...new Set(body.scopes)],
        rateLimitPerMinute: body.rateLimitPerMinute ?? 120, expiresAt: body.expiresAt ?? null, revokedAt: null, lastUsedAt: null, callCount: 0, createdAt: nowIso() }
      B.apiKeys.unshift(k)
      audit(userId, 'API_KEY_CREATED', 'API_KEY', k.id, k.name)
      return { key: keyView(k), secret: `${k.keyPrefix}_${btoa(hex + hex.slice(0, 8)).replaceAll('=', '')}` }
    }, { status: 201 }],
    ['post', `${ORG}/api-keys/:keyId/revoke`, ({ userId, params }) => {
      owner(userId)
      const k = B.apiKeys.find((x) => x.id === params.keyId) ?? notFound("Clé d'API")
      k.revokedAt ??= nowIso()
      audit(userId, 'API_KEY_REVOKED', 'API_KEY', k.id, k.name)
      return keyView(k)
    }],

    // ----- Transporteurs publiés (choix d'un transporteur imposé) ----------------------------
    ['get', '/api/v1/carriers/published', () => (db.profile.marketplaceStatus === 'PUBLISHED' ? [db.profile] : [])],
  ]
}
