-- Module booking : réservation d'une demande d'expédition prête (spec 03 US-B2B-04 CA3/CA4, US-B2B-06) et file
-- des demandes du transporteur (spec 05 US-COM-08, US-ADM-06).
--   * organisation cliente, demande d'origine et offre choisie (identifiants simples : autres modules) ;
--   * mode de règlement du transport (ONLINE : paiement PSP ; ON_ACCOUNT : compte B2B facturé périodiquement) ;
--   * snapshot du colis et de l'itinéraire (RG-TR-33), contre-remboursement à encaisser ;
--   * numéro de suivi attribué à la confirmation (repris par le module shipment) ;
--   * échéance de réponse du transporteur (SLA, refus automatique).
ALTER TABLE booking.booking
    ADD COLUMN organization_id     UUID,
    ADD COLUMN shipment_request_id UUID,
    ADD COLUMN service_offer_id    UUID,
    ADD COLUMN payment_mode        VARCHAR(15),
    ADD COLUMN parcel_snapshot     JSONB,
    ADD COLUMN cod_amount          NUMERIC(14, 2),
    ADD COLUMN cod_currency        VARCHAR(3),
    ADD COLUMN tracking_number     VARCHAR(30),
    ADD COLUMN acceptance_due_at   TIMESTAMPTZ,
    ADD CONSTRAINT ck_booking_payment_mode CHECK (payment_mode IS NULL OR payment_mode IN ('ONLINE', 'ON_ACCOUNT')),
    ADD CONSTRAINT ck_booking_cod CHECK ((cod_amount IS NULL) = (cod_currency IS NULL)
        AND (cod_amount IS NULL OR cod_amount >= 0));

-- Une demande d'expédition n'a qu'une réservation active : deux clics « Réserver » concurrents ne créent pas deux
-- réservations (la seconde transaction échoue sur l'index et répond 409). Une réservation refusée ou annulée
-- libère la demande, qui peut être réservée de nouveau.
CREATE UNIQUE INDEX uq_booking_active_shipment_request ON booking.booking (shipment_request_id)
    WHERE shipment_request_id IS NOT NULL AND status NOT IN ('REJECTED', 'CANCELLED');
CREATE UNIQUE INDEX uq_booking_tracking_number ON booking.booking (tracking_number)
    WHERE tracking_number IS NOT NULL;
-- File du commercial triée par échéance SLA, et job de refus automatique (index partiel : seules les demandes
-- en attente y figurent, il reste petit).
CREATE INDEX ix_booking_tenant_pending_due ON booking.booking (tenant_id, acceptance_due_at)
    WHERE status = 'PENDING_ACCEPTANCE';
CREATE INDEX ix_booking_pending_due ON booking.booking (acceptance_due_at)
    WHERE status = 'PENDING_ACCEPTANCE';
-- Réservations d'une organisation cliente (espace pro).
CREATE INDEX ix_booking_organization ON booking.booking (organization_id, created_at)
    WHERE organization_id IS NOT NULL;
