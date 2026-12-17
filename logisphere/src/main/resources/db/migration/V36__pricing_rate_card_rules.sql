-- Module pricing : grilles tarifaires (spec 05 US-COM-04/06) et devis (spec 02 US-CLI-05).
--   * RG-COM-02 : une grille sans aucun prix (base et prix/kg nuls) est refusée. NOT VALID : la règle s'applique
--     aux nouvelles lignes sans parcourir ni verrouiller les grilles existantes.
--   * Index commençant par tenant_id pour l'écran du commercial ; index de la clé étrangère quote.rate_card_id.
ALTER TABLE pricing.rate_card
    ADD CONSTRAINT ck_rate_card_has_price CHECK (base_price > 0 OR price_per_kg > 0) NOT VALID;

CREATE INDEX ix_rate_card_tenant_offer ON pricing.rate_card (tenant_id, service_offer_id, valid_from);
CREATE INDEX ix_quote_tenant ON pricing.quote (tenant_id, created_at);
CREATE INDEX ix_quote_rate_card ON pricing.quote (rate_card_id);
