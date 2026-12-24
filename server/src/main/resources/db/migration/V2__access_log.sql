-- Quién dijo ser al abrir el enlace. El paciente puede verlo; se borra junto con el enlace.
CREATE TABLE link_access (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_hash     BYTEA       NOT NULL REFERENCES health_link (id_hash) ON DELETE CASCADE,
    recipient   TEXT        NOT NULL CHECK (length(recipient) BETWEEN 1 AND 120),
    granted     BOOLEAN     NOT NULL,
    accessed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX link_access_link ON link_access (id_hash, accessed_at DESC);
