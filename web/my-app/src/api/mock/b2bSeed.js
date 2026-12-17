/**
 * Données de démonstration de l'espace client professionnel (mode simulé).
 * Organisation « Souk Digital » (e-commerçant) : propriétaire pro@souk.test, membre equipe@souk.test,
 * mot de passe motdepasse42. Formes identiques aux DTO du module customer du backend.
 */
const DAY = 86_400_000
const ago = (days, hour = 10) => {
  const d = new Date(Date.now() - days * DAY)
  d.setHours(hour, 0, 0, 0)
  return d.toISOString()
}
const id = (prefix, n) => `${prefix}000000-0000-4000-8000-${String(n).padStart(12, '0')}`

export const PRO_ORG_ID = id('e1', 1)

export function createB2bSeed() {
  const users = [
    { id: id('a2', 1), email: 'pro@souk.test', firstName: 'Yasmine', lastName: 'Alaoui', phone: '+212 661 11 22 33', locale: 'fr', status: 'ACTIVE' },
    { id: id('a2', 2), email: 'equipe@souk.test', firstName: 'Mehdi', lastName: 'Ouazzani', phone: null, locale: 'fr', status: 'ACTIVE' },
  ]
  const billingAddress = {
    id: id('e2', 1), label: 'Siège', contactName: 'Yasmine Alaoui', contactPhone: '+212 661 11 22 33', line1: '120 bd Anfa',
    line2: null, city: 'Casablanca', region: null, postalCode: '20050', countryCode: 'MA', latitude: null, longitude: null, favorite: false,
  }
  const organization = {
    id: PRO_ORG_ID, legalName: 'Souk Digital SARL', taxId: '001234567000089', billingEmail: 'compta@souk.test',
    billingAddressId: billingAddress.id, businessType: 'ECOMMERCE', billingAddress,
  }
  const customers = [
    { customerId: id('e3', 1), userId: users[0].id, organizationId: PRO_ORG_ID, organizationRole: 'OWNER', membershipStatus: 'ACTIVE', removedAt: null },
    { customerId: id('e3', 2), userId: users[1].id, organizationId: PRO_ORG_ID, organizationRole: 'MEMBER', membershipStatus: 'ACTIVE', removedAt: null },
  ]
  const r = (n, contactName, contactPhone, line1, city, postalCode) => ({
    id: id('e4', n), label: null, contactName, contactPhone, line1, line2: null, city, region: null, postalCode, countryCode: 'MA',
    latitude: null, longitude: null, favorite: false, archivedAt: null,
  })
  const recipients = [
    r(1, 'Amina El Fassi', '+212 661 23 45 67', '12 bd Zerktouni', 'Casablanca', '20000'),
    r(2, 'Hicham Bennis', '+212 662 98 76 54', '8 rue Patrice Lumumba', 'Rabat', '10000'),
    r(3, 'Khadija Lahlou', '+212 670 11 00 22', '45 av. Mohammed V', 'Marrakech', '40000'),
    r(4, 'Said Ait Lahcen', '+212 655 44 33 22', 'Lot. Al Wifaq n° 17', 'Agadir', '80000'),
    r(5, 'Nora Benkirane', '+212 668 12 12 12', '3 rue de Fès', 'Tanger', '90000'),
    r(6, 'Othmane Filali', '+212 677 89 01 23', '22 bd Allal Ben Abdellah', 'Fès', '30000'),
  ]
  const batches = [
    {
      id: id('e5', 1), source: 'CSV', fileName: 'commandes_semaine_48.csv', carrierStrategy: 'CHEAPEST', carrierTenantId: null,
      totalRows: 9, createdRows: 8, duplicateRows: 0, errorRows: 1, status: 'PARTIALLY_VALIDATED',
      errors: [{ line: 7, column: 'telephone', reason: 'numéro invalide' }], createdAt: ago(9, 9),
    },
    {
      id: id('e5', 2), source: 'CSV', fileName: 'commandes_semaine_49.csv', carrierStrategy: 'CHEAPEST', carrierTenantId: null,
      totalRows: 5, createdRows: 5, duplicateRows: 0, errorRows: 0, status: 'VALIDATED', errors: [], createdAt: ago(3, 9),
    },
  ]
  const cities = ['Casablanca', 'Rabat', 'Marrakech', 'Agadir', 'Tanger', 'Fès']
  const requests = Array.from({ length: 16 }, (_, i) => {
    const rec = recipients[i % recipients.length]
    const api = i >= 13
    const batch = api ? null : i < 8 ? batches[0] : batches[1]
    return {
      id: id('e6', i + 1), batchId: batch?.id ?? null, source: api ? 'API' : 'CSV', orderReference: `CMD-${String(1001 + i)}`,
      recipientName: rec.contactName, recipientPhone: rec.contactPhone, addressLine1: rec.line1, city: cities[i % cities.length],
      postalCode: rec.postalCode, countryCode: 'MA', weightKg: [1.2, 2.5, 0.8, 4, 3.1][i % 5], lengthCm: 30, widthCm: 20, heightCm: 15,
      contents: ['Vêtements', 'Cosmétiques', 'Accessoires', 'Chaussures'][i % 4], declaredValue: 300 + i * 25,
      codAmount: i % 3 === 0 ? null : 250 + i * 20, currency: 'MAD', carrierStrategy: 'CHEAPEST', carrierTenantId: null,
      status: i === 4 ? 'CANCELLED' : 'READY', bookingId: null, createdAt: ago(api ? i - 13 : i < 8 ? 9 : 3, 9 + (i % 6)), version: 0,
    }
  })
  const apiKeys = [
    {
      id: id('e7', 1), name: 'Boutique Shopify', keyPrefix: 'lsk_3fa9c2d1', scopes: ['quotes:read', 'bookings:write', 'tracking:read'],
      rateLimitPerMinute: 120, expiresAt: null, revokedAt: null, lastUsedAt: ago(0, 8), callCount: 3, status: 'ACTIVE', createdAt: ago(20),
    },
  ]
  return { users, b2b: { organizations: [organization], customers, recipients, batches, requests, apiKeys } }
}
