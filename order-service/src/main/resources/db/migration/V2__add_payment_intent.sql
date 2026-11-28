ALTER TABLE customer_orders ADD COLUMN payment_intent_id VARCHAR(100);
ALTER TABLE customer_orders ADD COLUMN payment_client_secret VARCHAR(255);
ALTER TABLE customer_orders ADD COLUMN payment_record_id BIGINT;
