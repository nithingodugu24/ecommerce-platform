ALTER TABLE payments
    ADD CONSTRAINT chk_payments_status CHECK (
        status IN ('PENDING', 'AUTHORIZED', 'FAILED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED', 'REFUND_FAILED')
    );

ALTER TABLE outbox_events
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_payment_outbox_status CHECK (status IN ('PENDING', 'PROCESSING', 'PROCESSED', 'FAILED'));
