-- El servidor guarda archivos que ya llegaron cifrados. No conoce la clave ni sabe de quién son.
CREATE TABLE health_link (
    id_hash            BYTEA       PRIMARY KEY CHECK (octet_length(id_hash) = 32),
    manage_hash        BYTEA       NOT NULL UNIQUE CHECK (octet_length(manage_hash) = 32),
    content_type       TEXT        NOT NULL CHECK (length(content_type) <= 100),
    ciphertext         TEXT        NOT NULL CHECK (length(ciphertext) <= 1000000),
    passcode_salt      BYTEA,
    passcode_hash      BYTEA,
    remaining_attempts SMALLINT    NOT NULL DEFAULT 10 CHECK (remaining_attempts >= 0),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at         TIMESTAMPTZ NOT NULL,
    CHECK (expires_at > created_at),
    CHECK ((passcode_salt IS NULL) = (passcode_hash IS NULL))
);

COMMENT ON COLUMN health_link.id_hash IS 'SHA-256 del identificador: quien robe la base no puede reconstruir los enlaces';
COMMENT ON COLUMN health_link.ciphertext IS 'JWE compacto (dir + A256GCM); la clave viaja solo en el QR';

CREATE INDEX health_link_expires ON health_link (expires_at);
