import assert from 'node:assert/strict'
import { createServer } from 'vite'

// Exercise the actual Axios mock routes (no browser, no network or permanent demo data).
const vite = await createServer({ server: { middlewareMode: true, hmr: false }, appType: 'custom' })
try {
  const { mockAdapter } = await vite.ssrLoadModule('/src/api/mock/adapter.js')
  const { TENANT_ID, PASSWORD } = await vite.ssrLoadModule('/src/api/mock/db.js')
  const org = '/api/v1/customers/me/organization'
  const tenant = '/api/v1/tenants/' + TENANT_ID
  const api = async (method, url, token, data, params, extraHeaders = {}) => mockAdapter({
    url, method, data, params, headers: { ...(token ? { Authorization: 'Bearer ' + token } : {}), ...extraHeaders },
  })
  const login = async (email) => (await api('post', '/api/v1/auth/login', null, { email, password: PASSWORD })).data.accessToken
  const admin = await login('admin@atlas.test')
  const dispatcher = await login('dispatch@atlas.test')
  const customer = await login('pro@souk.test')
  const shipmentRequest = (await api('post', org + '/shipment-requests', customer, {
    recipientName: 'Test', recipientPhone: '0600000001', addressLine1: 'Rue B',
    city: 'Rabat', countryCode: 'MA', weightKg: 2, contents: 'Livres',
  })).data
  let [booking] = (await api('post', org + '/bookings', customer, {
    requestIds: [shipmentRequest.id], offerId: 'of-atlas-1', pickupMode: 'HOME_PICKUP', paymentMode: 'ON_ACCOUNT',
  })).data
  if (booking.status !== 'CONFIRMED') booking = (await api('post', tenant + '/bookings/' + booking.id + '/accept',
    admin, null, { version: booking.version })).data
  assert.equal(booking.status, 'CONFIRMED')
  const clientListUrl = '/api/v1/customers/me/bookings'
  const clientHistoryUrl = `${clientListUrl}/${booking.id}/history`
  const publicUrl = '/api/v1/public/tracking'
  const guestUrl = `${publicUrl}/guest`
  const manageUrl = `${clientListUrl}/${booking.id}/guest-tracking`
  await assert.rejects(api('get', manageUrl, admin), e => e.response?.status === 404)
  await assert.rejects(api('post', `${manageUrl}/revoke`, admin), e => e.response?.status === 404)
  const guestLink = (await api('get', manageUrl, customer)).data
  const guestToken = guestLink.url.split('#token=')[1]
  assert.match(guestToken, /^[A-Za-z0-9_-]{43}$/)
  const guestHeaders = { 'X-Guest-Tracking-Token': guestToken }
  const initialGuest = (await api('get', guestUrl, null, null, null, guestHeaders)).data
  assert.equal(initialGuest.status, 'CREATED')
  assert.deepEqual(initialGuest.events, [])
  assert.ok(!('parcels' in initialGuest) && !('tenantId' in initialGuest))
  const member = await login('equipe@souk.test')
  const customerList = (await api('get', clientListUrl, customer)).data
  assert.ok(customerList.content.some(b => b.bookingId === booking.id && b.trackingNumber === booking.trackingNumber))
  const emptyClient = (await api('get', clientHistoryUrl, customer)).data
  assert.equal(emptyClient.status, 'CREATED')
  assert.deepEqual(emptyClient.events, [])
  assert.equal((await api('get', clientHistoryUrl, member)).data.trackingNumber, booking.trackingNumber)
  await assert.rejects(api('get', clientHistoryUrl, admin), e => e.response?.status === 404)
  await assert.rejects(api('get', clientHistoryUrl, null), e => e.response?.status === 401)
  assert.deepEqual((await api('get', publicUrl, null, null, { trackingNumber: booking.trackingNumber })).data,
    { status: 'CREATED', lastCity: null, estimatedDeliveryAt: null })
  const queue = async (token) => (await api('get', tenant + '/pickup-planning', token)).data.content
  const current = async () => (await queue(admin)).find(r => r.trackingNumber === booking.trackingNumber)
  assert.equal((await current()).status, 'CREATED')
  const labelUrl = org + '/bookings/' + booking.id + '/label'
  await assert.rejects(api('get', labelUrl, admin), e => e.response?.status === 404)
  const pdf = (await api('get', labelUrl, customer)).data
  assert.equal(pdf.type, 'application/pdf')
  const content = await pdf.text()
  assert.ok(content.startsWith('%PDF-1.4'))
  assert.ok(content.includes(booking.trackingNumber + '-1'))
  assert.equal(await (await api('get', labelUrl, customer)).data.text(), content)
  let row = await current()
  assert.equal(row.status, 'READY_FOR_PICKUP')
  const agencies = (await api('get', tenant + '/carrier/agencies', admin)).data
  const agencyId = agencies[0].id
  await api('post', tenant + '/pickup-planning/' + row.shipmentId + '/assign-agency', admin,
    { agencyId, version: row.version })
  row = (await queue(dispatcher)).find(r => r.shipmentId === row.shipmentId)
  assert.ok(row)
  const shipmentHistoryUrl = tenant + '/shipments/' + row.shipmentId + '/history'
  const operations = (await api('get', tenant + '/shipments', dispatcher, null, { tracking: booking.trackingNumber })).data
  assert.equal(operations.totalElements, 1)
  assert.equal(operations.content[0].id, row.shipmentId)
  const initialHistory = (await api('get', shipmentHistoryUrl, dispatcher)).data
  assert.equal(initialHistory.shipment.status, 'READY_FOR_PICKUP')
  assert.deepEqual(initialHistory.events, [])
  assert.deepEqual(initialHistory.missions, [])
  const planUrl = tenant + '/pickup-planning/' + row.shipmentId + '/plan'
  const scheduledDate = new Date(Date.now() + 86400000).toISOString().slice(0, 10)
  const body = { scheduledDate, version: row.version }
  const response = await api('post', planUrl, dispatcher, body)
  assert.equal(response.status, 201)
  const mission = response.data
  assert.equal(mission.parcelCount, 1)
  assert.deepEqual(mission.parcelIds, [row.parcelId])
  assert.equal(mission.agencyId, agencyId)
  assert.ok(mission.transportLegId)
  assert.equal(await current(), undefined)
  await assert.rejects(api('post', planUrl, dispatcher, body), e => e.response?.status === 409)
  const drivers = (await api('get', tenant + '/drivers', dispatcher)).data
  const driver = drivers.find(d => d.availability === 'AVAILABLE' && d.agencyId === agencyId && d.currentVehicleId)
  assert.ok(driver)
  const driverToken = await login(driver.email)
  await assert.rejects(api('get', shipmentHistoryUrl, driverToken), e => e.response?.status === 403)
  await assert.rejects(api('get', tenant + '/shipments/' + crypto.randomUUID() + '/history', dispatcher), e => e.response?.status === 404)
  const assignUrl = tenant + '/missions/' + mission.id + '/assign'
  const assignment = { driverId: driver.id, vehicleId: driver.currentVehicleId, version: mission.version }
  await assert.rejects(api('post', assignUrl, dispatcher, { ...assignment, directAcceptance: true }),
    e => e.response?.status === 422)
  const proposal = (await api('post', assignUrl, dispatcher, { ...assignment, directAcceptance: false })).data
  assert.equal(proposal.status, 'PLANNED')
  assert.equal(proposal.assignment.status, 'PROPOSED')
  const notifications = async () => (await api('get', tenant + '/my-mission-notifications', driverToken)).data
  assert.equal((await notifications())[0].templateCode, 'PICKUP_PROPOSED')
  await api('post', tenant + '/my-missions/' + mission.id + '/accept', driverToken)
  const cancelUrl = tenant + '/missions/' + mission.id + '/cancel'
  const cancelled = (await api('post', cancelUrl, dispatcher, { reason: 'Replanification' })).data
  assert.equal(cancelled.status, 'CANCELLED')
  assert.equal(cancelled.history.at(-1).status, 'REVOKED')
  assert.equal((await notifications())[0].templateCode, 'PICKUP_CANCELLED')
  await api('post', cancelUrl, dispatcher, { reason: 'Replanification' })
  assert.equal((await notifications()).length, 2)
  row = await current()
  const replanned = (await api('post', planUrl, dispatcher, { ...body, version: row.version })).data
  assert.equal(replanned.transportLegId, mission.transportLegId)
  assert.equal(await current(), undefined)
  let execution = tenant + '/my-missions/' + replanned.id
  const assignAgain = tenant + '/missions/' + replanned.id + '/assign'
  await api('post', assignAgain, dispatcher, { ...assignment, version: replanned.version })
  await api('post', execution + '/decline', driverToken, { reason: 'Indisponible' })
  const alerts = async () => (await api('get', tenant + '/dispatch-notifications', dispatcher)).data
  assert.equal((await alerts())[0].templateCode, 'PICKUP_DECLINED')
  const afterDecline = (await api('get', tenant + '/missions/' + replanned.id, dispatcher)).data
  await api('post', assignAgain, dispatcher, { ...assignment, version: afterDecline.version })
  await assert.rejects(api('get', execution + '/pickup-contact', driverToken), e => e.response?.status === 404)
  await api('post', execution + '/accept', driverToken)
  await assert.rejects(api('get', execution + '/pickup-contact', driverToken), e => e.response?.status === 404)
  await api('post', execution + '/start', driverToken)
  assert.ok((await api('get', execution + '/pickup-contact', driverToken)).data.line1)
  const failedExecution = execution
  const failureKey = { 'Idempotency-Key': crypto.randomUUID() }
  const failed = (await api('post', execution + '/fail', driverToken, { reason: 'MISSING_PARCEL' }, null, failureKey)).data
  assert.equal(failed.status, 'FAILED')
  assert.equal(failed.failureReason, 'MISSING_PARCEL')
  assert.equal((await alerts())[0].templateCode, 'PICKUP_FAILED')
  assert.deepEqual((await api('post', execution + '/fail', driverToken, { reason: 'MISSING_PARCEL' }, null, failureKey)).data, failed)
  await assert.rejects(api('post', execution + '/fail', driverToken, { reason: 'ABSENT' }, null, failureKey), e => e.response?.status === 422)
  assert.equal((await current()).status, 'READY_FOR_PICKUP')
  row = await current()
  const retry = (await api('post', planUrl, dispatcher, { ...body, version: row.version })).data
  assert.notEqual(retry.id, replanned.id)
  assert.equal(retry.transportLegId, replanned.transportLegId)
  execution = tenant + '/my-missions/' + retry.id
  await api('post', tenant + '/missions/' + retry.id + '/assign', dispatcher, { ...assignment, version: retry.version })
  await api('post', execution + '/accept', driverToken)
  await api('post', execution + '/start', driverToken)
  assert.deepEqual((await api('post', failedExecution + '/fail', driverToken, { reason: 'MISSING_PARCEL' }, null, failureKey)).data, failed)

  await assert.rejects(api('post', execution + '/complete', driverToken), e => e.response?.status === 409)
  await assert.rejects(api('post', execution + '/pickup-scan', driverToken, { barcode: 'wrong', condition: 'GOOD' }), e => e.response?.status === 422)
  const scan = { barcode: booking.trackingNumber + '-1', condition: 'DAMAGED' }
  assert.equal((await api('post', execution + '/pickup-scan', driverToken, scan)).data.damagePhotoRequired, true)
  const proof = async (kind) => {
    const form = new FormData()
    form.append('kind', kind)
    form.append('file', new Blob([Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl2nxEAAAAASUVORK5CYII=', 'base64')], { type: 'image/png' }), 'proof.png')
    return (await api('post', execution + '/pickup-proofs', driverToken, form)).data.id
  }
  const recoveryProofId = await proof('RECOVERY_PHOTO')
  const request = { ...scan, recoveryProofId, occurredAt: new Date().toISOString() }
  const headers = { 'Idempotency-Key': crypto.randomUUID() }
  await assert.rejects(api('post', execution + '/confirm-pickup', driverToken, request, null, headers), e => e.response?.status === 422)
  request.damagePhotoId = await proof('DAMAGE_PHOTO')
  const beforeCollection = (await api('get', tenant + '/missions/' + retry.id, dispatcher)).data
  const deliveryUrl = tenant + '/missions/' + retry.id + '/plan-delivery'
  await assert.rejects(api('post', deliveryUrl, dispatcher, { scheduledDate, version: beforeCollection.version }), e => e.response?.status === 409)
  const confirmed = (await api('post', execution + '/confirm-pickup', driverToken, request, null, headers)).data
  assert.equal(confirmed.shipmentStatus, 'PICKED_UP')
  assert.equal(confirmed.missionStatus, 'COMPLETED')
  await assert.rejects(api('post', execution + '/fail', driverToken, { reason: 'ABSENT' }, null, failureKey), e => e.response?.status === 409)
  assert.deepEqual((await api('post', execution + '/confirm-pickup', driverToken, request, null, headers)).data, confirmed)
  await assert.rejects(api('post', execution + '/confirm-pickup', driverToken, { ...request, condition: 'GOOD' }, null, headers), e => e.response?.status === 422)
  await assert.rejects(api('get', execution + '/pickup-contact', driverToken), e => e.response?.status === 404)
  assert.equal((await alerts())[0].templateCode, 'PICKUP_COMPLETED')
  assert.equal(await current(), undefined)
  const collectedMission = (await api('get', tenant + '/missions/' + retry.id, dispatcher)).data
  const planDelivery = { scheduledDate, version: collectedMission.version }
  const delivery = (await api('post', deliveryUrl, dispatcher, planDelivery)).data
  assert.equal(delivery.type, 'DELIVERY')
  assert.equal(delivery.status, 'PLANNED')
  assert.equal(delivery.transportLegId, retry.transportLegId)
  assert.deepEqual(delivery.parcelIds, retry.parcelIds)
  assert.equal(delivery.assignment.driverId, driver.id)
  assert.equal(delivery.assignment.vehicleId, driver.currentVehicleId)
  assert.equal(delivery.assignment.status, 'PROPOSED')
  await assert.rejects(api('post', deliveryUrl, dispatcher, planDelivery), e => e.response?.status === 409)
  let deliveryExecution = tenant + '/my-missions/' + delivery.id
  await assert.rejects(api('post', deliveryExecution + '/start', driverToken), e => e.response?.status === 422)
  await api('post', deliveryExecution + '/accept', driverToken)
  await api('post', deliveryExecution + '/start', driverToken)
  await assert.rejects(api('post', deliveryExecution + '/complete', driverToken), e => e.response?.status === 409)
  const loadRequest = { barcode: booking.trackingNumber + '-1', occurredAt: new Date().toISOString() }
  const loadKey = { 'Idempotency-Key': crypto.randomUUID() }
  await assert.rejects(api('post', deliveryExecution + '/scan-load', driverToken, { ...loadRequest, barcode: 'wrong' }, null, loadKey), e => e.response?.status === 422)
  const loaded = (await api('post', deliveryExecution + '/scan-load', driverToken, loadRequest, null, loadKey)).data
  assert.equal(loaded.shipmentStatus, 'IN_TRANSIT')
  assert.equal(loaded.missionStatus, 'IN_PROGRESS')
  assert.deepEqual((await api('post', deliveryExecution + '/scan-load', driverToken, loadRequest, null, loadKey)).data, loaded)
  await assert.rejects(api('post', deliveryExecution + '/scan-load', driverToken, { ...loadRequest, barcode: 'wrong' }, null, loadKey), e => e.response?.status === 422)
  await assert.rejects(api('post', deliveryExecution + '/scan-load', driverToken, loadRequest, null, { 'Idempotency-Key': crypto.randomUUID() }), e => e.response?.status === 409)
  assert.equal((await api('get', tenant + '/missions/' + delivery.id, dispatcher)).data.scannedParcelCount, 1)

  const statusUrl = org + '/bookings/' + booking.id + '/shipment-status'
  const departure = { occurredAt: new Date().toISOString() }
  const departureKey = { 'Idempotency-Key': crypto.randomUUID() }
  const departed = (await api('post', deliveryExecution + '/depart-delivery', driverToken, departure, null, departureKey)).data
  assert.equal(departed.shipmentStatus, 'OUT_FOR_DELIVERY')
  assert.deepEqual((await api('post', deliveryExecution + '/depart-delivery', driverToken, departure, null, departureKey)).data, departed)
  assert.equal((await api('get', statusUrl, customer)).data.shipmentStatus, 'OUT_FOR_DELIVERY')
  const form = new FormData()
  form.append('file', new Blob([Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl2nxEAAAAASUVORK5CYII=', 'base64')], { type: 'image/png' }), 'signature.png')
  const failureRequest = { reason: 'ABSENT', occurredAt: new Date().toISOString() }
  const deliveryFailureKey = { 'Idempotency-Key': crypto.randomUUID() }
  await assert.rejects(api('post', deliveryExecution + '/fail-delivery', driverToken, failureRequest, null, deliveryFailureKey), e => e.response?.status === 422)
  failureRequest.photoId = (await api('post', deliveryExecution + '/delivery-failure-photos', driverToken, form)).data.id
  const failure = (await api('post', deliveryExecution + '/fail-delivery', driverToken, failureRequest, null, deliveryFailureKey)).data
  assert.equal(failure.shipmentStatus, 'DELIVERY_FAILED')
  assert.equal(failure.missionStatus, 'FAILED')
  assert.deepEqual((await api('post', deliveryExecution + '/fail-delivery', driverToken, failureRequest, null, deliveryFailureKey)).data, failure)
  assert.equal((await alerts())[0].templateCode, 'DELIVERY_FAILED')
  const queueUrl = tenant + '/delivery-failures'
  const failedRow = (await api('get', queueUrl, dispatcher)).data.content.find(r => r.missionId === delivery.id)
  assert.equal(failedRow.attempts, 1)
  assert.equal(failedRow.maxAttempts, 3)
  assert.equal(failedRow.canRetry, true)
  const retryUrl = tenant + '/missions/' + delivery.id + '/retry-delivery'
  const retryRequest = { scheduledDate, version: failedRow.version, driverId: delivery.assignment.driverId, vehicleId: delivery.assignment.vehicleId }
  const deliveryRetry = (await api('post', retryUrl, dispatcher, retryRequest)).data
  assert.equal(deliveryRetry.retryOfMissionId, delivery.id)
  assert.deepEqual(deliveryRetry.parcelIds, delivery.parcelIds)
  await assert.rejects(api('post', retryUrl, dispatcher, retryRequest), e => e.response?.status === 409)
  deliveryExecution = tenant + '/my-missions/' + deliveryRetry.id
  await api('post', deliveryExecution + '/accept', driverToken)
  await api('post', deliveryExecution + '/start', driverToken)
  const retryLoad = (await api('post', deliveryExecution + '/scan-load', driverToken, { ...loadRequest, occurredAt: new Date().toISOString() }, null, { 'Idempotency-Key': crypto.randomUUID() })).data
  assert.equal(retryLoad.shipmentStatus, 'DELIVERY_FAILED')
  assert.equal((await api('get', statusUrl, customer)).data.shipmentStatus, 'DELIVERY_FAILED')
  assert.equal((await api('post', deliveryExecution + '/depart-delivery', driverToken, { occurredAt: new Date().toISOString() }, null, { 'Idempotency-Key': crypto.randomUUID() })).data.shipmentStatus, 'OUT_FOR_DELIVERY')
  const signatureId = (await api('post', deliveryExecution + '/delivery-signatures', driverToken, form)).data.id
  const pod = { barcode: loadRequest.barcode, recipientName: 'Recipient', signatureId, occurredAt: new Date().toISOString() }
  const podKey = { 'Idempotency-Key': crypto.randomUUID() }
  await assert.rejects(api('post', deliveryExecution + '/confirm-delivery', driverToken, pod, null, podKey), e => e.response?.status === 422)
  pod.locationJustification = 'GPS unavailable'
  const delivered = (await api('post', deliveryExecution + '/confirm-delivery', driverToken, pod, null, podKey)).data
  assert.equal(delivered.shipmentStatus, 'DELIVERED')
  assert.equal(delivered.missionStatus, 'COMPLETED')
  assert.deepEqual((await api('post', deliveryExecution + '/confirm-delivery', driverToken, pod, null, podKey)).data, delivered)
  assert.equal((await api('get', statusUrl, customer)).data.shipmentStatus, 'DELIVERED')
  await assert.rejects(api('post', deliveryExecution + '/confirm-delivery', driverToken, pod, null, { 'Idempotency-Key': crypto.randomUUID() }), e => e.response?.status === 409)
  const history = (await api('get', shipmentHistoryUrl, dispatcher)).data
  assert.equal(history.shipment.status, 'DELIVERED')
  assert.equal(history.segments[0].status, 'COMPLETED')
  assert.equal(history.parcels[0].status, 'DELIVERED')
  assert.deepEqual(history.events.map(e => e.type), ['FAILED', 'SCAN_PICKUP', 'SCAN_LOAD', 'OUT_FOR_DELIVERY', 'FAILED', 'SCAN_LOAD', 'OUT_FOR_DELIVERY', 'DELIVERED'])
  assert.ok(history.events.every(e => e.occurredAt && e.receivedAt && e.source === 'DRIVER_APP' && !('payload' in e)))
  assert.equal(history.events[1].proofs[0].id, recoveryProofId)
  assert.equal(history.events[4].proofs[0].id, failureRequest.photoId)
  assert.equal(history.events.at(-1).proofs[0].id, signatureId)
  assert.ok(history.missions.some(m => m.status === 'CANCELLED' && m.history.some(a => a.status === 'REVOKED')))
  assert.ok(history.missions.some(m => m.id === replanned.id && m.history.some(a => a.status === 'DECLINED')))
  assert.ok(history.missions.some(m => m.id === deliveryRetry.id && m.history.some(a => a.status === 'ACCEPTED')))
  assert.equal((await api('get', tenant + '/missions/' + retry.id + '/pickup-proofs/' + recoveryProofId, dispatcher)).data.type, 'image/png')
  assert.equal((await api('get', tenant + '/missions/' + deliveryRetry.id + '/delivery-signatures/' + signatureId, dispatcher)).data.type, 'image/png')
  await assert.rejects(api('get', tenant + '/missions/' + retry.id + '/pickup-proofs/' + signatureId, dispatcher), e => e.response?.status === 404)
  const clientHistory = (await api('get', clientHistoryUrl, customer)).data
  assert.equal(clientHistory.status, 'DELIVERED')
  assert.equal(clientHistory.parcels[0].status, 'DELIVERED')
  assert.deepEqual(clientHistory.events.map(e => e.type), history.events.map(e => e.type))
  assert.ok(clientHistory.events.every(e => Object.keys(e).sort().join(',') === 'city,occurredAt,type'))
  assert.deepEqual(Object.keys(clientHistory.deliveryProof).sort(), ['deliveredAt', 'method'])
  assert.equal(clientHistory.deliveryProof.method, 'SIGNATURE')
  assert.ok(!('missions' in clientHistory) && !('tenantId' in clientHistory))
  const guestHistory = (await api('get', guestUrl, null, null, null, guestHeaders)).data
  assert.equal(guestHistory.status, 'DELIVERED')
  assert.deepEqual(guestHistory.deliveryProof, clientHistory.deliveryProof)
  assert.deepEqual(guestHistory.events, clientHistory.events)
  assert.deepEqual(Object.keys(guestHistory).sort(), ['carrierName', 'deliveryProof', 'estimatedDeliveryAt', 'events', 'status', 'trackingNumber'])
  const revokedLink = (await api('post', `${manageUrl}/revoke`, customer)).data
  assert.equal(revokedLink.revoked, true)
  assert.equal(revokedLink.url, null)
  await assert.rejects(api('get', guestUrl, null, null, null, guestHeaders), e => e.response?.status === 404)
  await assert.rejects(api('get', guestUrl, null, null, null, { 'X-Guest-Tracking-Token': 'invalid' }), e => e.response?.status === 404)
  const publicSummary = (await api('get', publicUrl, null, null, { trackingNumber: booking.trackingNumber.toLowerCase() })).data
  assert.deepEqual(publicSummary, { status: 'DELIVERED', lastCity: booking.destinationCity, estimatedDeliveryAt: null })
  for (let i = 0; i < 14; i++) {
    const invalid = i % 2 === 0
    await assert.rejects(api('get', publicUrl, null, null, { trackingNumber: invalid ? 'invalid!' : 'LS000000000000' }), e => e.response?.status === (invalid ? 400 : 404))
  }
  await assert.rejects(api('get', publicUrl, null, null, { trackingNumber: booking.trackingNumber }), e => e.response?.status === 429 && Number(e.response.headers['retry-after']) > 0)
  console.log('Mock workflow OK: label authorization, stable PDF, readiness, agency, plan, conflict, proposal, driver acceptance, cancellation, notifications, segment reuse, refusal, start, private contact, scan, required proof, idempotent pickup, failed pickup, alert and replan, direct delivery, idempotent load, departure, private delivery failure, retry, POD, Business status, operational timeline, private documents, customer history, anonymous three-field tracking, guest tracking and revocation, IP rate limit.')
} finally {
  await vite.close()
}
