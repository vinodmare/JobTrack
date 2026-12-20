/**
 * Token storage policy:
 *  - access token (15 min): module memory only, so it never touches disk and dies with the tab;
 *  - refresh token (7 days): localStorage, so a reload or new tab can restore the session.
 * Trade-off: localStorage is readable by any script on the page, so an XSS bug could steal the refresh token.
 * This app renders no raw HTML and sets no inline scripts; httpOnly cookies would need CSRF handling (see README).
 */
const REFRESH_KEY = 'jobtrack.refreshToken';

let accessToken: string | null = null;

function safeStorage(): Storage | null {
  try {
    return window.localStorage;
  } catch {
    return null;
  }
}

export const tokenStore = {
  getAccess: (): string | null => accessToken,
  getRefresh: (): string | null => safeStorage()?.getItem(REFRESH_KEY) ?? null,
  setTokens(access: string, refresh: string): void {
    accessToken = access;
    safeStorage()?.setItem(REFRESH_KEY, refresh);
  },
  clear(): void {
    accessToken = null;
    safeStorage()?.removeItem(REFRESH_KEY);
  },
};
