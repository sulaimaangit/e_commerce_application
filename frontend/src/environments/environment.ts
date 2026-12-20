export const environment = {
  apiBaseUrl: '/api',
  /**
   * Optional override of the public Google OAuth client id. Leave empty to use the one the backend serves from
   * GET /api/auth/config (set by GOOGLE_CLIENT_ID); it is public and never a secret.
   */
  googleClientId: '',
} as const;
