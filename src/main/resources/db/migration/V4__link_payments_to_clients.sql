ALTER TABLE payments ADD COLUMN client_id UUID REFERENCES clients (id);
UPDATE payments SET client_id = '00000000-0000-0000-0000-000000000000';
ALTER TABLE payments ALTER COLUMN client_id SET NOT NULL;
CREATE INDEX idx_payments_client_created_at ON payments (client_id, created_at DESC);

-- Idempotency keys are a short-lived cache; they become scoped per client.
DELETE FROM idempotency_keys;
ALTER TABLE idempotency_keys ADD COLUMN client_id UUID NOT NULL REFERENCES clients (id);
ALTER TABLE idempotency_keys DROP CONSTRAINT idempotency_keys_pkey;
ALTER TABLE idempotency_keys ADD PRIMARY KEY (client_id, key);
