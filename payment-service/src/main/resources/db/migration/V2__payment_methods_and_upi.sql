ALTER TABLE payments
    ADD COLUMN payment_method VARCHAR(32) NOT NULL DEFAULT 'CARD_DEMO' AFTER amount,
    ADD COLUMN upi_id VARCHAR(100) NULL AFTER transaction_ref,
    ADD COLUMN upi_uri VARCHAR(512) NULL AFTER upi_id,
    ADD COLUMN utr_reference VARCHAR(64) NULL AFTER upi_uri;
