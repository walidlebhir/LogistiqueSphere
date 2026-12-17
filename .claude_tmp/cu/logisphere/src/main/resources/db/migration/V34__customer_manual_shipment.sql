-- Espace client professionnel : création d'une expédition unitaire depuis l'espace pro (un seul colis,
-- sans fichier). Nouveau canal MANUAL pour les demandes d'expédition ; les lots d'import restent CSV / API.
ALTER TABLE customer.shipment_request DROP CONSTRAINT ck_shipment_request_source;
ALTER TABLE customer.shipment_request
    ADD CONSTRAINT ck_shipment_request_source CHECK (source IN ('CSV', 'API', 'MANUAL'));
