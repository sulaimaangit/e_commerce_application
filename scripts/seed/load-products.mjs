#!/usr/bin/env node
// Loads scripts/seed/rigforge-products.json into a running RigForge store through the admin API,
// so every product goes through the normal validation and gets its inventory record.
//
// Usage:
//   ADMIN_EMAIL=... ADMIN_PASSWORD=... node scripts/seed/load-products.mjs [--site http://localhost:8000] [--dry-run]
//   node scripts/seed/load-products.mjs --env backend/.env           (reads ADMIN_EMAIL / ADMIN_PASSWORD from the file)
//
// Safe to re-run: a product whose exact name already exists in the shop is skipped, never changed.
// Categories, subcategories and brands are matched by name (case-insensitive) and must already exist.
import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const option = (name, fallback) => (args.includes(name) ? args[args.indexOf(name) + 1] : fallback);

const envFile = option('--env', null);
const fileEnv = envFile
  ? Object.fromEntries(readFileSync(envFile, 'utf8').split(/\r?\n/)
      .filter((line) => /^[A-Z_]+=/.test(line))
      .map((line) => [line.slice(0, line.indexOf('=')), line.slice(line.indexOf('=') + 1).replace(/^"|"$/g, '')]))
  : {};
const email = process.env.ADMIN_EMAIL ?? fileEnv.ADMIN_EMAIL;
const password = process.env.ADMIN_PASSWORD ?? fileEnv.ADMIN_PASSWORD;
const site = option('--site', process.env.SITE ?? 'http://localhost:8000').replace(/\/$/, '');
const dryRun = flag('--dry-run');
if (!email || !password) {
  console.error('Set ADMIN_EMAIL and ADMIN_PASSWORD, or pass --env path/to/.env');
  process.exit(2);
}

const seed = JSON.parse(readFileSync(join(dirname(fileURLToPath(import.meta.url)), 'rigforge-products.json'), 'utf8'));

async function call(method, path, body, token) {
  const response = await fetch(site + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { json = text; }
  return { status: response.status, body: json };
}

const login = await call('POST', '/api/auth/login', { email, password });
if (login.status !== 200 || !login.body?.token) {
  console.error(`Admin sign-in failed (${login.status}): ${login.body?.message ?? ''}`);
  process.exit(1);
}
const token = login.body.token;

const key = (value) => value.trim().toLowerCase();
const categories = (await call('GET', '/api/categories?includeInactive=true', undefined, token)).body;
const brands = (await call('GET', '/api/brands?includeInactive=true', undefined, token)).body;
const categoryByName = new Map(categories.map((c) => [key(c.name), c]));
const brandByName = new Map(brands.map((b) => [key(b.name), b]));

// Every product name already in the shop (all pages), to keep re-runs from creating duplicates.
const existing = new Set();
for (let page = 0; ; page++) {
  const result = (await call('GET', `/api/products?size=100&page=${page}`)).body;
  const items = result.content ?? result.items ?? [];
  items.forEach((p) => existing.add(key(p.name)));
  const totalPages = result.totalPages ?? result.page?.totalPages ?? 1;
  if (page + 1 >= totalPages || !items.length) break;
}

const problems = [];
const toCreate = [];
for (const item of seed.products) {
  const category = categoryByName.get(key(item.category));
  const brand = brandByName.get(key(item.brand));
  const subcategory = item.subcategory
    ? category?.subcategories.find((s) => key(s.name) === key(item.subcategory))
    : null;
  if (!category) problems.push(`${item.name}: no category "${item.category}"`);
  else if (!category.active) problems.push(`${item.name}: category "${item.category}" is inactive`);
  if (!brand) problems.push(`${item.name}: no brand "${item.brand}"`);
  else if (!brand.active) problems.push(`${item.name}: brand "${item.brand}" is inactive`);
  if (item.subcategory && !subcategory) problems.push(`${item.name}: no subcategory "${item.subcategory}" in "${item.category}"`);
  else if (subcategory && !subcategory.active) problems.push(`${item.name}: subcategory "${item.subcategory}" is inactive`);
  if (!category || !brand || (item.subcategory && !subcategory)) continue;
  if (existing.has(key(item.name))) continue;
  toCreate.push({
    name: item.name,
    description: item.description,
    price: item.price,
    stockQuantity: item.stock ?? seed.defaultStock ?? 0,
    brandId: brand.id,
    categoryId: category.id,
    subcategoryId: subcategory?.id ?? null,
    specs: Object.entries(item.specs ?? {}).map(([label, value]) => ({ label, value })),
  });
}

if (problems.length) {
  console.error('Fix these before loading (nothing was created):');
  problems.forEach((p) => console.error('  - ' + p));
  process.exit(1);
}
const skipped = seed.products.length - toCreate.length;
console.log(`${seed.products.length} products in the seed: ${toCreate.length} to create, ${skipped} already in the shop.`);
if (dryRun) {
  toCreate.forEach((p) => console.log(`  would create: ${p.name}  ₹${p.price}`));
  process.exit(0);
}

let created = 0;
for (const product of toCreate) {
  const result = await call('POST', '/api/products', product, token);
  if (result.status === 201 || result.status === 200) created++;
  else console.error(`  failed (${result.status}) ${product.name}: ${result.body?.message ?? ''} ${JSON.stringify(result.body?.fieldErrors ?? [])}`);
}
console.log(`Created ${created} of ${toCreate.length}.`);
process.exit(created === toCreate.length ? 0 : 1);
