-- Map existing products onto the master data. Nothing is deleted: unmatched products fall back to
-- 'Uncategorised' / 'Unbranded' and the legacy text columns stay untouched.

UPDATE products p
SET category_id = COALESCE(
    (SELECT c.id FROM categories c WHERE lower(c.name) = lower(trim(p.category)) ORDER BY c.id LIMIT 1),
    (SELECT c.id FROM categories c WHERE lower(c.name) = 'uncategorised'))
WHERE p.category_id IS NULL;

UPDATE products p
SET brand_id = COALESCE(
    (SELECT b.id FROM brands b WHERE lower(b.name) = lower(trim(p.brand)) ORDER BY b.id LIMIT 1),
    (SELECT b.id FROM brands b WHERE lower(b.name) = 'unbranded'))
WHERE p.brand_id IS NULL;

UPDATE products p
SET subcategory_id = s.id
FROM subcategories s
WHERE p.subcategory_id IS NULL
  AND p.sub_category IS NOT NULL
  AND s.category_id = p.category_id
  AND lower(s.name) = lower(trim(p.sub_category));

ALTER TABLE products ALTER COLUMN brand_id SET NOT NULL;
ALTER TABLE products ALTER COLUMN category_id SET NOT NULL;
