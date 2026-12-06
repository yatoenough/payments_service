CREATE TABLE clients
(
    id             UUID PRIMARY KEY,
    name           VARCHAR(100) NOT NULL,
    api_key_hash   CHAR(64)     NOT NULL UNIQUE,
    api_key_prefix VARCHAR(12)  NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Owner of payments created before authentication existed. Inactive and its hash
-- is not valid hex output of SHA-256 for any key, so it can never authenticate.
INSERT INTO clients (id, name, api_key_hash, api_key_prefix, active)
VALUES ('00000000-0000-0000-0000-000000000000', 'legacy', repeat('x', 64), 'legacy', FALSE);
