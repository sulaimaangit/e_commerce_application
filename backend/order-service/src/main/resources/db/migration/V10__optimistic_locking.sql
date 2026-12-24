-- Row versions, so that two simultaneous changes to an order or payment (an edit and the payment for it, say) can no
-- longer silently overwrite each other. Additive: existing rows start at 0.
ALTER TABLE customer_orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE payments ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- counting a customer's open orders when a new one is placed
CREATE INDEX IF NOT EXISTS idx_customer_orders_owner_status ON customer_orders (owner_email, status);
