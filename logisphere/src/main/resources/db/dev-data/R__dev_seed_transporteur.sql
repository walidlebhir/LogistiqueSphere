-- =====================================================================================================
-- DONNÉES DE DÉMONSTRATION — PROFIL dev UNIQUEMENT (jamais en production).
-- Chargées par Flyway seulement si spring.profiles.active=dev (voir application-dev.yaml).
-- Migration « répétable » (R__) : rejouée si ce fichier change ; chaque INSERT est idempotent (ON CONFLICT).
--
-- Entreprise de transport « Atlas Express » (ACTIVE), mot de passe de tous les comptes : motdepasse42
--   admin@atlas.test       ADMIN
--   dispatch@atlas.test    DISPATCHER (agence Casablanca)
--   flotte@atlas.test      FLEET_MANAGER
--   agent@atlas.test       AGENT (agence Casablanca)
--   chauffeur1@atlas.test  DRIVER (permis B,C)     chauffeur2@atlas.test DRIVER (B)    chauffeur3@atlas.test DRIVER (A, permis bientôt expiré)
-- =====================================================================================================

-- Entreprise (tenant) et profil public
INSERT INTO tenant.tenant (id, odoo_ref, name, status, provisioning_key, activated_at, created_at, updated_at, version,
                           submitted_at, default_currency, timezone, default_locale, auto_accept_bookings)
VALUES ('0190a000-0000-7000-8000-000000000001', 'ODOO-DEV-ATLAS', 'Atlas Express SARL', 'ACTIVE', 'dev-seed-atlas',
        now(), now(), now(), 0, now(), 'MAD', 'Africa/Casablanca', 'fr', false)
ON CONFLICT (id) DO NOTHING;

INSERT INTO carrier.carrier (id, tenant_id, legal_name, display_name, description, public_email, public_phone,
                             rating_count, marketplace_status, created_at, updated_at)
VALUES ('0190a000-0000-7000-8000-000000000011', '0190a000-0000-7000-8000-000000000001', 'Atlas Express SARL',
        'Atlas Express', 'Messagerie express et fret national', 'contact@atlas.test', '+212522000000', 0,
        'PUBLISHED', now(), now())
ON CONFLICT (id) DO NOTHING;

-- Comptes utilisateurs (mot de passe : motdepasse42, BCrypt coût 12)
INSERT INTO identity.app_user (id, email, phone, first_name, last_name, locale, mfa_enabled, email_verified_at, status,
                               created_at, updated_at, password_hash, failed_login_attempts)
VALUES ('0190a000-0000-7000-8000-000000000101', 'admin@atlas.test', '+212600000101', 'Youssef', 'Alaoui', 'fr', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0),
       ('0190a000-0000-7000-8000-000000000102', 'dispatch@atlas.test', '+212600000102', 'Salma', 'Bennani', 'fr', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0),
       ('0190a000-0000-7000-8000-000000000103', 'flotte@atlas.test', '+212600000103', 'Karim', 'Tazi', 'fr', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0),
       ('0190a000-0000-7000-8000-000000000104', 'agent@atlas.test', '+212600000104', 'Nadia', 'Chraibi', 'fr', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0),
       ('0190a000-0000-7000-8000-000000000105', 'chauffeur1@atlas.test', '+212600000105', 'Hamid', 'Ouazzani', 'fr', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0),
       ('0190a000-0000-7000-8000-000000000106', 'chauffeur2@atlas.test', '+212600000106', 'Rachid', 'El Idrissi', 'ar', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0),
       ('0190a000-0000-7000-8000-000000000107', 'chauffeur3@atlas.test', '+212600000107', 'Omar', 'Fassi', 'fr', false, now(), 'ACTIVE', now(), now(), '$2b$12$t3blPMt2mxwCTZVMnw9NUOLv22o1qtlqdALw.3bB8Yv4Q0D0Xr6ge', 0)
ON CONFLICT (id) DO NOTHING;

-- Sites : deux agences et un hub
INSERT INTO carrier.agency (id, tenant_id, name, code, line1, city, postal_code, country_code, latitude, longitude,
                            relay_point, status, created_at, updated_at)
VALUES ('0190a000-0000-7000-8000-000000000301', '0190a000-0000-7000-8000-000000000001', 'Agence Casablanca', 'CAS-01',
        '45 boulevard Zerktouni', 'Casablanca', '20250', 'MA', 33.589886, -7.603869, true, 'ACTIVE', now(), now()),
       ('0190a000-0000-7000-8000-000000000302', '0190a000-0000-7000-8000-000000000001', 'Agence Rabat', 'RAB-01',
        '12 avenue Mohammed V', 'Rabat', '10000', 'MA', 34.020882, -6.841650, false, 'ACTIVE', now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO carrier.hub (id, tenant_id, name, code, line1, city, postal_code, country_code, capacity_m3, status,
                         created_at, updated_at)
VALUES ('0190a000-0000-7000-8000-000000000311', '0190a000-0000-7000-8000-000000000001', 'Hub Ain Sebaa', 'HUB-CAS',
        'Zone industrielle Ain Sebaa', 'Casablanca', '20250', 'MA', 1500.00, 'ACTIVE', now(), now())
ON CONFLICT (id) DO NOTHING;

-- Employés
INSERT INTO tenant.employee (id, tenant_id, user_id, agency_id, role, status, invited_at, joined_at, created_at, updated_at)
VALUES ('0190a000-0000-7000-8000-000000000201', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000101', NULL, 'ADMIN', 'ACTIVE', now(), now(), now(), now()),
       ('0190a000-0000-7000-8000-000000000202', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000102', '0190a000-0000-7000-8000-000000000301', 'DISPATCHER', 'ACTIVE', now(), now(), now(), now()),
       ('0190a000-0000-7000-8000-000000000203', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000103', NULL, 'FLEET_MANAGER', 'ACTIVE', now(), now(), now(), now()),
       ('0190a000-0000-7000-8000-000000000204', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000104', '0190a000-0000-7000-8000-000000000301', 'AGENT', 'ACTIVE', now(), now(), now(), now()),
       ('0190a000-0000-7000-8000-000000000205', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000105', '0190a000-0000-7000-8000-000000000301', 'DRIVER', 'ACTIVE', now(), now(), now(), now()),
       ('0190a000-0000-7000-8000-000000000206', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000106', '0190a000-0000-7000-8000-000000000301', 'DRIVER', 'ACTIVE', now(), now(), now(), now()),
       ('0190a000-0000-7000-8000-000000000207', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000107', '0190a000-0000-7000-8000-000000000302', 'DRIVER', 'ACTIVE', now(), now(), now(), now())
ON CONFLICT (id) DO NOTHING;

-- Flotte : statuts et échéances variés pour les tableaux de bord et les alertes J-30 / J-7
INSERT INTO fleet.vehicle (id, tenant_id, agency_id, plate_number, label, type, max_weight_kg, max_volume_m3,
                           equipment, insurance_expiry, inspection_expiry, status, created_at, updated_at, version)
VALUES ('0190a000-0000-7000-8000-000000000401', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000301',
        '12345-A-6', 'Renault Master', 'VAN', 1200, 12.5, '["TAIL_LIFT"]', CURRENT_DATE + 200, CURRENT_DATE + 120, 'AVAILABLE', now(), now(), 0),
       ('0190a000-0000-7000-8000-000000000402', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000301',
        '23456-B-6', 'Iveco Daily', 'VAN', 1500, 16.0, NULL, CURRENT_DATE + 25, CURRENT_DATE + 300, 'AVAILABLE', now(), now(), 0),
       ('0190a000-0000-7000-8000-000000000403', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000301',
        '34567-D-6', 'Mercedes Actros', 'TRUCK', 12000, 45.0, '["REFRIGERATED"]', CURRENT_DATE + 365, CURRENT_DATE + 5, 'AVAILABLE', now(), now(), 0),
       ('0190a000-0000-7000-8000-000000000404', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000302',
        '45678-H-1', 'Yamaha NMAX', 'MOTORBIKE', 30, 0.20, NULL, CURRENT_DATE + 90, CURRENT_DATE + 90, 'MAINTENANCE', now(), now(), 0),
       ('0190a000-0000-7000-8000-000000000405', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000302',
        '56789-W-1', 'Peugeot Boxer', 'VAN', 1100, 11.0, NULL, CURRENT_DATE - 3, CURRENT_DATE + 60, 'OUT_OF_SERVICE', now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

-- Dossiers chauffeurs
INSERT INTO driver.driver (id, tenant_id, employee_id, license_number, license_category, license_expiry,
                           current_vehicle_id, availability, skills, created_at, updated_at, version)
VALUES ('0190a000-0000-7000-8000-000000000501', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000205',
        'C-778899', 'B,C', CURRENT_DATE + 900, '0190a000-0000-7000-8000-000000000401', 'OFF_DUTY', '["FRAGILE","REFRIGERATED"]', now(), now(), 0),
       ('0190a000-0000-7000-8000-000000000502', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000206',
        'B-445566', 'B', CURRENT_DATE + 400, '0190a000-0000-7000-8000-000000000402', 'OFF_DUTY', '["FRAGILE"]', now(), now(), 0),
       ('0190a000-0000-7000-8000-000000000503', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000207',
        'A-112233', 'A,B', CURRENT_DATE + 20, NULL, 'OFF_DUTY', NULL, now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

-- Missions d'aujourd'hui et de demain (agence Casablanca)
INSERT INTO dispatch.mission (id, tenant_id, type, scheduled_date, route_order, status, created_at, updated_at, version,
                              agency_id, label, window_start, window_end)
VALUES ('0190a000-0000-7000-8000-000000000601', '0190a000-0000-7000-8000-000000000001', 'PICKUP', CURRENT_DATE, 1, 'ASSIGNED', now(), now(), 0,
        '0190a000-0000-7000-8000-000000000301', 'Collectes Maarif', CURRENT_DATE + time '08:00', CURRENT_DATE + time '11:00'),
       ('0190a000-0000-7000-8000-000000000602', '0190a000-0000-7000-8000-000000000001', 'DELIVERY', CURRENT_DATE, 2, 'PLANNED', now(), now(), 0,
        '0190a000-0000-7000-8000-000000000301', 'Tournée Casablanca Nord', CURRENT_DATE + time '13:00', CURRENT_DATE + time '17:00'),
       ('0190a000-0000-7000-8000-000000000603', '0190a000-0000-7000-8000-000000000001', 'TRANSFER', CURRENT_DATE, 3, 'PLANNED', now(), now(), 0,
        '0190a000-0000-7000-8000-000000000301', 'Navette Casablanca → Rabat', NULL, NULL),
       ('0190a000-0000-7000-8000-000000000604', '0190a000-0000-7000-8000-000000000001', 'DELIVERY', CURRENT_DATE + 1, 1, 'PLANNED', now(), now(), 0,
        '0190a000-0000-7000-8000-000000000301', 'Tournée Ain Diab', CURRENT_DATE + 1 + time '09:00', CURRENT_DATE + 1 + time '12:00')
ON CONFLICT (id) DO NOTHING;

-- Affectations : 601 acceptée (chauffeur 1), 602 proposée (chauffeur 2)
INSERT INTO dispatch.driver_assignment (id, mission_id, driver_id, vehicle_id, assigned_by, assigned_at, status,
                                        created_at, updated_at, responded_at)
VALUES ('0190a000-0000-7000-8000-000000000701', '0190a000-0000-7000-8000-000000000601', '0190a000-0000-7000-8000-000000000501',
        '0190a000-0000-7000-8000-000000000401', '0190a000-0000-7000-8000-000000000202', now(), 'ACCEPTED', now(), now(), now()),
       ('0190a000-0000-7000-8000-000000000702', '0190a000-0000-7000-8000-000000000602', '0190a000-0000-7000-8000-000000000502',
        '0190a000-0000-7000-8000-000000000402', '0190a000-0000-7000-8000-000000000202', now(), 'PROPOSED', now(), now(), NULL)
ON CONFLICT (id) DO NOTHING;

-- Incident ouvert : panne du véhicule hors service
INSERT INTO shipment.incident (id, tenant_id, vehicle_id, type, description, status, reported_by, created_at, updated_at)
VALUES ('0190a000-0000-7000-8000-000000000801', '0190a000-0000-7000-8000-000000000001', '0190a000-0000-7000-8000-000000000405',
        'BREAKDOWN', 'Embrayage défaillant, véhicule immobilisé au dépôt de Rabat', 'OPEN',
        '0190a000-0000-7000-8000-000000000207', now(), now())
ON CONFLICT (id) DO NOTHING;
