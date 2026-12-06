UPDATE cart SET version = 0 WHERE version IS NULL;

ALTER TABLE cart
    ALTER COLUMN version SET DEFAULT 0,
    ALTER COLUMN version SET NOT NULL;

ALTER TABLE cart_items
    DROP CONSTRAINT IF EXISTS cart_items_cart_id_fkey;

ALTER TABLE cart_items
    ADD CONSTRAINT cart_items_cart_id_fkey
        FOREIGN KEY (cart_id) REFERENCES cart (id) ON DELETE CASCADE;

ALTER TABLE cart_items
    ADD CONSTRAINT chk_cart_items_quantity_max CHECK (quantity <= 10000);
