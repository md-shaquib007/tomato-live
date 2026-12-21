CREATE TABLE payment_events (
    id UUID PRIMARY KEY,
    external_event_id VARCHAR(255) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    order_id UUID NOT NULL REFERENCES orders(id),
    amount NUMERIC(12, 2) NOT NULL,
    signature_timestamp BIGINT NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL,
    payload_hash VARCHAR(128) NOT NULL
);
