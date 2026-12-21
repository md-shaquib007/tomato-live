ALTER TABLE orders
    ADD CONSTRAINT uq_orders_customer_idempotency UNIQUE (customer_id, idempotency_key);

ALTER TABLE payment_events
    ADD CONSTRAINT uq_payment_events_external_id UNIQUE (external_event_id);

CREATE UNIQUE INDEX uq_assignments_active_order
    ON assignments (order_id)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_orders_status ON orders (status);
CREATE INDEX idx_orders_customer_id ON orders (customer_id);
CREATE INDEX idx_orders_restaurant_id ON orders (restaurant_id);
CREATE INDEX idx_orders_assigned_rider_id ON orders (assigned_rider_id);

CREATE INDEX idx_offers_order_rider_status ON dispatch_offers (order_id, rider_id, status);
CREATE INDEX idx_offers_rider_status_expires ON dispatch_offers (rider_id, status, expires_at);
CREATE INDEX idx_offers_status_expires ON dispatch_offers (status, expires_at);

CREATE INDEX idx_riders_online_last_seen ON riders (online, last_seen_at);

CREATE INDEX idx_payment_events_external_id ON payment_events (external_event_id);
CREATE INDEX idx_payment_events_order_id ON payment_events (order_id);

CREATE INDEX idx_rider_locations_rider_recorded ON rider_locations (rider_id, recorded_at DESC);
CREATE INDEX idx_outbox_events_published_created ON outbox_events (published, created_at);
