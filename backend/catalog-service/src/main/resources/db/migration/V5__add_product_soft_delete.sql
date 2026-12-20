-- Products are soft-deleted so existing inventory reservations and order history stay consistent.
ALTER TABLE products ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_products_not_deleted ON products (id) WHERE deleted = FALSE;
