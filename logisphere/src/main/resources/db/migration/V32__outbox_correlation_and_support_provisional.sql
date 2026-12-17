-- Envoi Spring Boot → Odoo (spéc. 15 §1, RG-TR-41/44) :
--   * outbox_event.correlation_id : propagé à Odoo dans l'en-tête X-Correlation-Id ;
--   * index de la file par agrégat (ordre d'envoi garanti par agrégat).
ALTER TABLE odoointegration.outbox_event ADD COLUMN correlation_id VARCHAR(64);
CREATE INDEX ix_outbox_aggregate ON odoointegration.outbox_event (aggregate_id, created_at)
    WHERE status IN ('PENDING', 'FAILED');

-- RG-SUP-02 : un ticket est créé localement avec un numéro provisoire (« PENDING-… ») puis relié au ticket Odoo
-- dès que l'outbox l'a transmis. Index pour lister les tickets d'un tenant.
CREATE INDEX ix_support_tenant ON support.support_ticket_reference (tenant_id);
-- Objet du ticket conservé localement pour la liste « Mes tickets » (le détail reste dans Odoo Helpdesk).
ALTER TABLE support.support_ticket_reference ADD COLUMN subject VARCHAR(200);
