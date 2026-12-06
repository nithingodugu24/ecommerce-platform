CREATE INDEX IF NOT EXISTS idx_products_active_category ON products (active, lower(category));

ALTER TABLE outbox_events
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_product_outbox_status CHECK (status IN ('PENDING', 'PROCESSING', 'PROCESSED', 'FAILED'));
