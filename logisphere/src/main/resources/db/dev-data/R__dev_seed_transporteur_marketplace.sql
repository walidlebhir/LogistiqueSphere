-- =====================================================================================================
-- DONNÉES DE DÉMONSTRATION DE LA MARKETPLACE PUBLIQUE — PROFIL dev UNIQUEMENT (jamais en production).
-- Rejouée après R__dev_seed_transporteur.sql (ordre alphabétique des migrations répétables) : elle complète
-- « Atlas Express » et ajoute d'autres entreprises de livraison. Chaque INSERT est idempotent (ON CONFLICT).
--
-- Ce que la démonstration doit montrer (spec 01 US-VIS-01 à 03, RG-VIS-01/02) :
--   Atlas Express    PUBLISHED, tenant ACTIVE    → visible (Casablanca, Rabat, Marrakech ; express + relais/COD)
--   Badr Logistique  PUBLISHED, tenant ACTIVE    → visible (Tanger, Fès ; fret et messagerie ; Tétouan exclue)
--   Oasis Froid      PUBLISHED, tenant ACTIVE    → visible (Souss-Massa sauf Tiznit ; frigorifique)
--   Sahara Cargo     PUBLISHED, tenant SUSPENDED → INVISIBLE (RG-VIS-01 : l'entreprise suspendue est filtrée)
--   Rif Coursiers    HIDDEN,    tenant ACTIVE    → INVISIBLE (profil non publié)
--
-- Comptes clients de démonstration (avis vérifiés), mot de passe : motdepasse42
--   client1@demo.test, client2@demo.test (particuliers)
-- =====================================================================================================

-- ------------------------------------------------------------------ Entreprises (tenants)
INSERT INTO tenant.tenant (id, odoo_ref, name, status, provisioning_key, activated_at, created_at, updated_at, version,
                           submitted_at, default_currency, timezone, default_locale, auto_accept_bookings,
                           suspension_reason)
VALUES ('0190b000-0000-7000-8000-000000000002', 'ODOO-DEV-BADR', 'Badr Logistique SA', 'ACTIVE', 'dev-seed-badr',
        now(), now(), now(), 0, now(), 'MAD', 'Africa/Casablanca', 'fr', false, NULL),
       ('0190b000-0000-7000-8000-000000000003', 'ODOO-DEV-OASIS', 'Oasis Froid SARL', 'ACTIVE', 'dev-seed-oasis',
        now(), now(), now(), 0, now(), 'MAD', 'Africa/Casablanca', 'fr', false, NULL),
       ('0190b000-0000-7000-8000-000000000004', 'ODOO-DEV-SAHARA', 'Sahara Cargo SARL', 'SUSPENDED', 'dev-seed-sahara',
        now(), now(), now(), 0, now(), 'MAD', 'Africa/Casablanca', 'fr', false, 'UNPAID'),
       ('0190b000-0000-7000-8000-000000000005', 'ODOO-DEV-RIF', 'Rif Coursiers SARL', 'ACTIVE', 'dev-seed-rif',
        now(), now(), now(), 0, now(), 'MAD', 'Africa/Casablanca', 'ar', false, NULL)
ON CONFLICT (id) DO NOTHING;

-- ------------------------------------------------------------------ Profils publics
INSERT INTO carrier.carrier (id, tenant_id, legal_name, display_name, description, public_email, public_phone,
                             opening_hours, terms, rating_avg, rating_count, marketplace_status, created_at, updated_at)
VALUES ('0190b000-0000-7000-8000-000000000012', '0190b000-0000-7000-8000-000000000002', 'Badr Logistique SA',
        'Badr Logistique',
        'Transport de marchandises et messagerie entre le Nord et le Centre du Maroc. Lots complets, palettes et colis '
        || 'volumineux, avec hayon élévateur. Enlèvement en entrepôt et livraison sur rendez-vous.',
        'contact@badr.test', '+212539000000',
        ('[{"day":"MONDAY","opens":"08:00:00","closes":"18:00:00"},{"day":"TUESDAY","opens":"08:00:00","closes":"18:00:00"},'
        || '{"day":"WEDNESDAY","opens":"08:00:00","closes":"18:00:00"},{"day":"THURSDAY","opens":"08:00:00","closes":"18:00:00"},'
        || '{"day":"FRIDAY","opens":"08:00:00","closes":"17:00:00"}]')::jsonb,
        'Marchandise emballée par l''expéditeur. Responsabilité limitée à la valeur déclarée. Réclamation sous 48 h.',
        4.50, 2, 'PUBLISHED', now(), now()),
       ('0190b000-0000-7000-8000-000000000013', '0190b000-0000-7000-8000-000000000003', 'Oasis Froid SARL',
        'Oasis Froid',
        'Spécialiste du transport sous température dirigée (0 à 4 °C et surgelé) dans la région Souss-Massa : '
        || 'produits frais, pharmacie, restauration.',
        'contact@oasis.test', '+212528000000',
        ('[{"day":"MONDAY","opens":"06:00:00","closes":"14:00:00"},{"day":"WEDNESDAY","opens":"06:00:00","closes":"14:00:00"},'
        || '{"day":"FRIDAY","opens":"06:00:00","closes":"14:00:00"},{"day":"SATURDAY","opens":"06:00:00","closes":"12:00:00"}]')::jsonb,
        'Chaîne du froid garantie et tracée. Toute rupture constatée à la livraison doit être signalée sur le bon.',
        NULL, 0, 'PUBLISHED', now(), now()),
       ('0190b000-0000-7000-8000-000000000014', '0190b000-0000-7000-8000-000000000004', 'Sahara Cargo SARL',
        'Sahara Cargo', 'Fret vers le Sud. (Entreprise suspendue : ne doit jamais apparaître sur la marketplace.)',
        'contact@sahara.test', '+212528111111', NULL, NULL, 3.00, 1, 'PUBLISHED', now(), now()),
       ('0190b000-0000-7000-8000-000000000015', '0190b000-0000-7000-8000-000000000005', 'Rif Coursiers SARL',
        'Rif Coursiers', 'Coursiers à moto à Al Hoceima. (Profil masqué : invisible sur la marketplace.)',
        'contact@rif.test', '+212539222222', NULL, NULL, NULL, 0, 'HIDDEN', now(), now())
ON CONFLICT (id) DO NOTHING;

-- Atlas Express (créé par R__dev_seed_transporteur.sql) : horaires et conditions générales s'ils sont vides.
UPDATE carrier.carrier
SET opening_hours = ('[{"day":"MONDAY","opens":"08:30:00","closes":"19:00:00"},{"day":"TUESDAY","opens":"08:30:00","closes":"19:00:00"},'
                    || '{"day":"WEDNESDAY","opens":"08:30:00","closes":"19:00:00"},{"day":"THURSDAY","opens":"08:30:00","closes":"19:00:00"},'
                    || '{"day":"FRIDAY","opens":"08:30:00","closes":"19:00:00"},{"day":"SATURDAY","opens":"09:00:00","closes":"13:00:00"}]')::jsonb,
    terms         = 'Colis de 30 kg maximum. Remboursement de la valeur déclarée en cas de perte. Annulation gratuite avant la collecte.',
    description   = 'Messagerie express et fret national. Livraison en 24 h entre Casablanca et Rabat, collecte à domicile, '
                    || 'dépôt en point relais et paiement à la livraison.'
WHERE id = '0190a000-0000-7000-8000-000000000011' AND opening_hours IS NULL;

-- ------------------------------------------------------------------ Zones de couverture
INSERT INTO carrier.coverage_zone (id, tenant_id, name, country_code, region, city, postal_codes, excluded,
                                   created_at, updated_at)
VALUES ('0190b000-0000-7000-8000-000000000101', '0190a000-0000-7000-8000-000000000001', 'Grand Casablanca', 'MA', 'Casablanca-Settat', 'Casablanca', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000102', '0190a000-0000-7000-8000-000000000001', 'Rabat-Salé', 'MA', 'Rabat-Salé-Kénitra', 'Rabat', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000103', '0190a000-0000-7000-8000-000000000001', 'Marrakech', 'MA', 'Marrakech-Safi', 'Marrakech', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000111', '0190b000-0000-7000-8000-000000000002', 'Région du Nord', 'MA', 'Tanger-Tétouan-Al Hoceïma', NULL, NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000112', '0190b000-0000-7000-8000-000000000002', 'Tanger', 'MA', NULL, 'Tanger', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000113', '0190b000-0000-7000-8000-000000000002', 'Fès', 'MA', 'Fès-Meknès', 'Fès', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000114', '0190b000-0000-7000-8000-000000000002', 'Tétouan (non desservie)', 'MA', NULL, 'Tétouan', NULL, true, now(), now()),
       ('0190b000-0000-7000-8000-000000000115', '0190b000-0000-7000-8000-000000000002', 'Casablanca', 'MA', NULL, 'Casablanca', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000121', '0190b000-0000-7000-8000-000000000003', 'Souss-Massa', 'MA', 'Souss-Massa', NULL, NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000122', '0190b000-0000-7000-8000-000000000003', 'Agadir', 'MA', NULL, 'Agadir', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000123', '0190b000-0000-7000-8000-000000000003', 'Tiznit (non desservie)', 'MA', NULL, 'Tiznit', NULL, true, now(), now()),
       ('0190b000-0000-7000-8000-000000000131', '0190b000-0000-7000-8000-000000000004', 'Laâyoune', 'MA', NULL, 'Laâyoune', NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000141', '0190b000-0000-7000-8000-000000000005', 'Al Hoceïma', 'MA', NULL, 'Al Hoceïma', NULL, false, now(), now())
ON CONFLICT (id) DO NOTHING;

-- ------------------------------------------------------------------ Offres de service (seules les PUBLISHED sont visibles)
INSERT INTO marketplace.service_offer (id, tenant_id, carrier_id, name, service_type, transport_mode, scope,
                                       max_weight_kg, max_length_cm, home_pickup, relay_dropoff, cod_allowed,
                                       estimated_days_min, estimated_days_max, status, created_at, updated_at, version)
VALUES ('0190b000-0000-7000-8000-000000000201', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000011',
        'Express 24 h', 'EXPRESS', 'ROAD', 'NATIONAL', 30, 120, true, false, false, 1, 1, 'PUBLISHED', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000202', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000011',
        'Standard relais', 'RELAY', 'ROAD', 'NATIONAL', 20, 100, false, true, true, 2, 3, 'PUBLISHED', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000203', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000011',
        'Fret national (brouillon)', 'FREIGHT', 'ROAD', 'NATIONAL', 2000, NULL, true, false, false, 2, 4, 'DRAFT', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000211', '0190b000-0000-7000-8000-000000000002', '0190b000-0000-7000-8000-000000000012',
        'Fret palettes Nord-Centre', 'FREIGHT', 'ROAD', 'NATIONAL', 12000, 1360, true, false, false, 2, 4, 'PUBLISHED', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000212', '0190b000-0000-7000-8000-000000000002', '0190b000-0000-7000-8000-000000000012',
        'Messagerie standard', 'STANDARD', 'ROAD', 'NATIONAL', 50, 150, true, false, true, 2, 3, 'PUBLISHED', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000221', '0190b000-0000-7000-8000-000000000003', '0190b000-0000-7000-8000-000000000013',
        'Frais 0-4 °C jour même', 'SPECIALIZED', 'ROAD', 'NATIONAL', 1500, 240, true, false, false, 0, 1, 'PUBLISHED', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000231', '0190b000-0000-7000-8000-000000000004', '0190b000-0000-7000-8000-000000000014',
        'Fret Sud', 'FREIGHT', 'ROAD', 'NATIONAL', 20000, NULL, true, false, false, 3, 6, 'PUBLISHED', now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

-- ------------------------------------------------------------------ Flottes (privées : seules des capacités agrégées sortent)
INSERT INTO fleet.vehicle (id, tenant_id, agency_id, plate_number, label, type, max_weight_kg, max_volume_m3,
                           equipment, insurance_expiry, inspection_expiry, status, created_at, updated_at, version)
VALUES ('0190b000-0000-7000-8000-000000000301', '0190b000-0000-7000-8000-000000000002', NULL, '10001-A-40', 'Volvo FH', 'SEMI_TRAILER', 25000, 90, '["TAIL_LIFT"]', CURRENT_DATE + 300, CURRENT_DATE + 200, 'AVAILABLE', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000302', '0190b000-0000-7000-8000-000000000002', NULL, '10002-A-40', 'Renault T', 'TRUCK', 12000, 45, '["TAIL_LIFT"]', CURRENT_DATE + 300, CURRENT_DATE + 200, 'IN_USE', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000303', '0190b000-0000-7000-8000-000000000002', NULL, '10003-A-40', 'Iveco Daily', 'VAN', 1500, 16, NULL, CURRENT_DATE + 300, CURRENT_DATE + 200, 'AVAILABLE', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000304', '0190b000-0000-7000-8000-000000000002', NULL, '10004-A-40', 'Iveco Daily', 'VAN', 1500, 16, NULL, CURRENT_DATE + 300, CURRENT_DATE + 200, 'MAINTENANCE', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000311', '0190b000-0000-7000-8000-000000000003', NULL, '20001-J-9', 'Isuzu frigo', 'TRUCK', 5000, 22, '["REFRIGERATED"]', CURRENT_DATE + 300, CURRENT_DATE + 200, 'AVAILABLE', now(), now(), 0),
       ('0190b000-0000-7000-8000-000000000312', '0190b000-0000-7000-8000-000000000003', NULL, '20002-J-9', 'Ford Transit frigo', 'VAN', 1000, 10, '["REFRIGERATED"]', CURRENT_DATE + 300, CURRENT_DATE + 200, 'AVAILABLE', now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

-- ------------------------------------------------------------------ Clients et réservations livrées (support des avis vérifiés)
INSERT INTO identity.app_user (id, email, phone, first_name, last_name, locale, mfa_enabled, email_verified_at, status,
                               created_at, updated_at, password_hash, failed_login_attempts)
VALUES ('0190b000-0000-7000-8000-000000000401', 'client1@demo.test', '+212600000401', 'Imane', 'Berrada', 'fr', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0),
       ('0190b000-0000-7000-8000-000000000402', 'client2@demo.test', '+212600000402', 'Mehdi', 'Lahlou', 'ar', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO customer.customer (id, user_id, type, organization_id, org_role, marketing_consent, created_at, updated_at)
VALUES ('0190b000-0000-7000-8000-000000000411', '0190b000-0000-7000-8000-000000000401', 'INDIVIDUAL', NULL, NULL, false, now(), now()),
       ('0190b000-0000-7000-8000-000000000412', '0190b000-0000-7000-8000-000000000402', 'INDIVIDUAL', NULL, NULL, false, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO booking.booking (id, reference, channel, customer_id, tenant_id, sender_address_id, recipient_address_id,
                             pickup_mode, total_amount, currency, status, created_at, updated_at, confirmed_at, version)
VALUES ('0190b000-0000-7000-8000-000000000501', 'LF-DEMO-000001', 'MARKETPLACE', '0190b000-0000-7000-8000-000000000411', '0190a000-0000-7000-8000-000000000001',
        '0190b000-0000-7000-8000-000000000591', '0190b000-0000-7000-8000-000000000592', 'HOME_PICKUP', 45.00, 'MAD', 'CONFIRMED', now() - interval '20 days', now() - interval '18 days', now() - interval '20 days', 0),
       ('0190b000-0000-7000-8000-000000000502', 'LF-DEMO-000002', 'MARKETPLACE', '0190b000-0000-7000-8000-000000000412', '0190a000-0000-7000-8000-000000000001',
        '0190b000-0000-7000-8000-000000000591', '0190b000-0000-7000-8000-000000000592', 'RELAY_DROPOFF', 30.00, 'MAD', 'CONFIRMED', now() - interval '12 days', now() - interval '10 days', now() - interval '12 days', 0),
       ('0190b000-0000-7000-8000-000000000503', 'LF-DEMO-000003', 'MARKETPLACE', '0190b000-0000-7000-8000-000000000411', '0190a000-0000-7000-8000-000000000001',
        '0190b000-0000-7000-8000-000000000591', '0190b000-0000-7000-8000-000000000592', 'HOME_PICKUP', 45.00, 'MAD', 'CONFIRMED', now() - interval '6 days', now() - interval '5 days', now() - interval '6 days', 0),
       ('0190b000-0000-7000-8000-000000000504', 'LF-DEMO-000004', 'MARKETPLACE', '0190b000-0000-7000-8000-000000000412', '0190b000-0000-7000-8000-000000000002',
        '0190b000-0000-7000-8000-000000000591', '0190b000-0000-7000-8000-000000000592', 'HOME_PICKUP', 380.00, 'MAD', 'CONFIRMED', now() - interval '15 days', now() - interval '12 days', now() - interval '15 days', 0),
       ('0190b000-0000-7000-8000-000000000505', 'LF-DEMO-000005', 'MARKETPLACE', '0190b000-0000-7000-8000-000000000411', '0190b000-0000-7000-8000-000000000002',
        '0190b000-0000-7000-8000-000000000591', '0190b000-0000-7000-8000-000000000592', 'HOME_PICKUP', 95.00, 'MAD', 'CONFIRMED', now() - interval '4 days', now() - interval '2 days', now() - interval '4 days', 0)
ON CONFLICT (id) DO NOTHING;

-- ------------------------------------------------------------------ Avis (un par réservation ; le REJECTED n'est jamais affiché)
INSERT INTO review.review (id, booking_id, customer_id, carrier_id, rating, comment, carrier_reply, moderation_status,
                           created_at, updated_at)
VALUES ('0190b000-0000-7000-8000-000000000601', '0190b000-0000-7000-8000-000000000501', '0190b000-0000-7000-8000-000000000411', '0190a000-0000-7000-8000-000000000011',
        5, 'Colis récupéré à domicile le matin, livré à Rabat le lendemain. Parfait.', 'Merci pour votre confiance !', 'APPROVED', now() - interval '17 days', now() - interval '17 days'),
       ('0190b000-0000-7000-8000-000000000602', '0190b000-0000-7000-8000-000000000502', '0190b000-0000-7000-8000-000000000412', '0190a000-0000-7000-8000-000000000011',
        4, 'Point relais pratique, un jour de retard sur l''estimation.', NULL, 'APPROVED', now() - interval '9 days', now() - interval '9 days'),
       ('0190b000-0000-7000-8000-000000000603', '0190b000-0000-7000-8000-000000000503', '0190b000-0000-7000-8000-000000000411', '0190a000-0000-7000-8000-000000000011',
        1, 'Avis rejeté par la modération (propos injurieux) : ne doit pas apparaître.', NULL, 'REJECTED', now() - interval '4 days', now() - interval '4 days'),
       ('0190b000-0000-7000-8000-000000000604', '0190b000-0000-7000-8000-000000000504', '0190b000-0000-7000-8000-000000000412', '0190b000-0000-7000-8000-000000000012',
        5, 'Deux palettes livrées à Fès sans casse, chauffeur très professionnel.', 'Au plaisir de vous revoir.', 'APPROVED', now() - interval '11 days', now() - interval '11 days'),
       ('0190b000-0000-7000-8000-000000000605', '0190b000-0000-7000-8000-000000000505', '0190b000-0000-7000-8000-000000000411', '0190b000-0000-7000-8000-000000000012',
        4, 'Bon service, prévenir un peu plus tôt de l''heure de passage.', NULL, 'APPROVED', now() - interval '1 day', now() - interval '1 day')
ON CONFLICT (id) DO NOTHING;

-- Note d'Atlas alignée sur ses avis approuvés (5 et 4).
UPDATE carrier.carrier SET rating_avg = 4.50, rating_count = 2
WHERE id = '0190a000-0000-7000-8000-000000000011' AND rating_count = 0;
