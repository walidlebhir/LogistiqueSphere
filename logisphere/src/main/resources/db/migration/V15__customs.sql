-- Module customs : documents douaniers des expéditions internationales.
CREATE TABLE customs.customs_document (
    id             UUID           PRIMARY KEY,
    tenant_id      UUID           NOT NULL REFERENCES tenant.tenant (id),
    shipment_id    UUID           NOT NULL REFERENCES shipment.shipment (id),
    doc_type       VARCHAR(25)    NOT NULL,
    hs_code        VARCHAR(12),
    description    VARCHAR(255),
    quantity       INTEGER,
    declared_value NUMERIC(14, 2),
    currency       VARCHAR(3),
    origin_country VARCHAR(2),
    duties_payer   VARCHAR(10),
    customs_status VARCHAR(20)    NOT NULL,
    file_url       TEXT,
    created_at     TIMESTAMPTZ    NOT NULL,
    updated_at     TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_customs_doc_type CHECK (doc_type IN ('COMMERCIAL_INVOICE', 'CN22', 'CN23', 'PACKING_LIST', 'CERTIFICATE_OF_ORIGIN')),
    CONSTRAINT ck_customs_quantity CHECK (quantity IS NULL OR quantity > 0),
    CONSTRAINT ck_customs_duties_payer CHECK (duties_payer IS NULL OR duties_payer IN ('SENDER', 'RECIPIENT')),
    CONSTRAINT ck_customs_status CHECK (customs_status IN ('DRAFT', 'SUBMITTED', 'CLEARED', 'HELD', 'REJECTED'))
);
CREATE INDEX ix_customs_document_shipment ON customs.customs_document (shipment_id);
