CREATE INDEX IF NOT EXISTS idx_payments_order_created_at ON payments(order_id, created_at DESC);
