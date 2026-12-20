CREATE TABLE idempotency_keys(
       idempotency_key  VARCHAR(128) PRIMARY KEY,
       request_hash VARCHAR(64) NOT NULL,
       response_status INT NOT NULL,
       response_body  TEXT NOT NULL,
       created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
