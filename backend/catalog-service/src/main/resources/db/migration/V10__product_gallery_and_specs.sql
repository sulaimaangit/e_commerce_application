-- Product detail pages: extra gallery images and a specifications table, both in display order.
-- Additive only: products.image_url stays the main image, and existing rows need no backfill.
CREATE TABLE product_images (
    product_id BIGINT        NOT NULL REFERENCES products (id),
    position   INTEGER       NOT NULL,
    url        VARCHAR(1000) NOT NULL,
    PRIMARY KEY (product_id, position)
);

CREATE TABLE product_specs (
    product_id BIGINT       NOT NULL REFERENCES products (id),
    position   INTEGER      NOT NULL,
    label      VARCHAR(80)  NOT NULL,
    value      VARCHAR(300) NOT NULL,
    PRIMARY KEY (product_id, position)
);
