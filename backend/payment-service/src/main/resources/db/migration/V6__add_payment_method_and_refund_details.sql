-- Payment method, provider, paid time and refund details. Additive only.
ALTER TABLE payments
    ADD COLUMN payment_method VARCHAR(20),
    ADD COLUMN provider VARCHAR(20),
    ADD COLUMN paid_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN refund_status VARCHAR(20) NOT NULL DEFAULT 'NONE',
    ADD COLUMN refund_amount NUMERIC(12,2),
    ADD COLUMN refund_reference VARCHAR(100),
    ADD COLUMN refunded_at TIMESTAMP WITH TIME ZONE;

-- Real Stripe intents become CARD; stub intents (pi_test_...) have no real method, so UNKNOWN.
UPDATE payments SET
    provider = CASE WHEN gateway_intent_id LIKE 'pi_test\_%' THEN 'stub' ELSE 'stripe' END,
    payment_method = CASE WHEN gateway_intent_id LIKE 'pi_test\_%' THEN 'UNKNOWN' ELSE 'CARD' END;

UPDATE payments SET paid_at = updated_at WHERE status = 'SUCCEEDED';
UPDATE payments SET refund_status = 'REFUNDED', refund_amount = amount, refunded_at = updated_at
WHERE status = 'REFUNDED';

ALTER TABLE payments ALTER COLUMN payment_method SET NOT NULL;
ALTER TABLE payments ALTER COLUMN provider SET NOT NULL;
ALTER TABLE payments ADD CONSTRAINT chk_payments_method
    CHECK (payment_method IN ('CARD', 'UPI', 'CASH_ON_DELIVERY', 'NET_BANKING', 'UNKNOWN'));
ALTER TABLE payments ADD CONSTRAINT chk_payments_refund_status CHECK (refund_status IN ('NONE', 'REFUNDED'));
CREATE INDEX idx_payments_method ON payments (payment_method);
