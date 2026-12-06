UPDATE inventory SET status = 'ACTIVE' WHERE status IS NULL;
UPDATE inventory_reservations SET status = 'RESERVED' WHERE status IS NULL;

ALTER TABLE inventory
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_inventory_status CHECK (status IN ('ACTIVE', 'INACTIVE'));

ALTER TABLE inventory_reservations
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_inventory_reservation_status CHECK (status IN ('RESERVED', 'COMMITTED', 'RELEASED', 'EXPIRED'));

ALTER TABLE reservation_items
    DROP CONSTRAINT IF EXISTS reservation_items_reservation_id_fkey;

ALTER TABLE reservation_items
    ADD CONSTRAINT reservation_items_reservation_id_fkey
        FOREIGN KEY (reservation_id) REFERENCES inventory_reservations (id) ON DELETE CASCADE;
