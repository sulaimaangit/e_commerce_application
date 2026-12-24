/** Shared look of the single-purpose auth pages (verify, forgot, reset, confirm). */
export const AUTH_CARD_STYLES = `
  :host { display: block; }
  .card { max-width: 32rem; margin: 3rem auto; padding: 2rem; border: 1px solid var(--line); border-radius: var(--radius); background: var(--surface, #fff); }
  .eyebrow { display: block; margin-bottom: 0.4rem; }
  h1 { font-size: 1.9rem; letter-spacing: -0.04em; margin: 0 0 0.8rem; }
  p { line-height: 1.6; }
  form { display: grid; gap: 0.35rem; margin-top: 1rem; }
  label { font-weight: 700; font-size: 0.85rem; margin-top: 0.7rem; }
  input { min-height: 2.75rem; border: 1px solid var(--line); border-radius: 0.55rem; padding: 0.5rem 0.7rem; background: #fff; width: 100%; box-sizing: border-box; }
  .hint { color: var(--muted); font-size: 0.85rem; }
  .alert { color: var(--danger); font-size: 0.9rem; }
  .success { background: var(--brand-tint); color: var(--brand); border-radius: 0.6rem; padding: 0.8rem 1rem; font-weight: 600; }
  .actions { display: flex; gap: 0.7rem; flex-wrap: wrap; margin-top: 1.2rem; }
  .spinner { color: var(--muted); }
`;
