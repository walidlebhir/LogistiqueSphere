-- Module document : métadonnées de fichiers en stockage objet privé.
CREATE TABLE document.document_metadata (
    id           UUID         PRIMARY KEY,
    owner_type   VARCHAR(30)  NOT NULL,
    owner_id     UUID         NOT NULL,
    tenant_id    UUID         REFERENCES tenant.tenant (id),
    storage_key  VARCHAR(300) NOT NULL,
    file_name    VARCHAR(255),
    content_type VARCHAR(100) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    sha256       VARCHAR(64),
    status       VARCHAR(15)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_document_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_document_size CHECK (size_bytes > 0),
    CONSTRAINT ck_document_status CHECK (status IN ('UPLOADING', 'AVAILABLE', 'QUARANTINED', 'DELETED'))
);
CREATE INDEX ix_document_owner ON document.document_metadata (owner_type, owner_id);
