import 'server-only';

export interface AuthenticatedUser {
  /** Stable, opaque user ID obtained from a verified server session. */
  id: string;
}

/**
 * Authentication is intentionally not configured yet.
 * Replace this adapter with your verified session provider when it is chosen.
 * Never use request JSON, an arbitrary header or a query parameter as identity.
 */
export async function getAuthenticatedUser(
  _request: Request,
): Promise<AuthenticatedUser | null> {
  return null;
}
