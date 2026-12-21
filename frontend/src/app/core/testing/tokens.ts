/** An unsigned access-token lookalike carrying the given claims, for tests that only read the payload. */
export function tokenWith(claims: Record<string, unknown>): string {
  return `h.${btoa(JSON.stringify(claims))}.s`;
}

export const verifiedToken = tokenWith({ role: 'ROLE_USER', emailVerified: true });
export const unverifiedToken = tokenWith({ role: 'ROLE_USER', emailVerified: false });
