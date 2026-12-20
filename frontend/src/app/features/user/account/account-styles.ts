/** Styles shared by the account sections. */
export const ACCOUNT_FORM_STYLES = `
  :host { display: block; }
  form { display: grid; gap: 0.35rem; max-width: 34rem; }
  label { font-weight: 700; font-size: 0.85rem; margin-top: 0.7rem; }
  input, select, textarea { min-height: 2.75rem; border: 1px solid var(--line); border-radius: 0.55rem; padding: 0.5rem 0.7rem; background: #fff; width: 100%; }
  small.hint { color: var(--muted); }
  .row { display: grid; grid-template-columns: 1fr 1fr; gap: 0.8rem; }
  .actions { display: flex; gap: 0.6rem; margin-top: 1rem; flex-wrap: wrap; }
  .alert { color: var(--danger); font-size: 0.9rem; }
  .ok { color: var(--brand); font-weight: 700; }
  @media (max-width: 520px) { .row { grid-template-columns: 1fr; } }
`;
