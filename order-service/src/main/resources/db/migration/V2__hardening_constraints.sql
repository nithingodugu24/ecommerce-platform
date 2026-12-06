UPDATE orders SET order_status = 'CREATED' WHERE order_status IS NULL;
UPDATE orders SET total_amount = 0 WHERE total_amount IS NULL;

ALTER TABLE orders
    ALTER COLUMN order_status SET NOT NULL,
    ALTER COLUMN total_amount SET NOT NULL,
    ADD CONSTRAINT chk_orders_status CHECK (order_status IN ('CREATED', 'PENDING', 'CONFIRMED', 'CANCELLED', 'FAILED'));

ALTER TABLE order_items
    ALTER COLUMN order_id SET NOT NULL,
    ALTER COLUMN product_id SET NOT NULL,
    ALTER COLUMN price SET NOT NULL,
    ALTER COLUMN quantity SET NOT NULL;

ALTER TABLE order_items
    DROP CONSTRAINT IF EXISTS order_items_order_id_fkey;

ALTER TABLE order_items
    ADD CONSTRAINT order_items_order_id_fkey
        FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE;

ALTER TABLE outbox_events
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_order_outbox_status CHECK (status IN ('PENDING', 'PROCESSING', 'PROCESSED', 'FAILED'));
