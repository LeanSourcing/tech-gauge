/**
 * The access token lives only in memory: never in localStorage, sessionStorage, logs or URLs. After a page load the
 * login is restored with the refresh token cookie, which the browser keeps and scripts cannot read.
 */
let accessToken: string | null = null

export function getAccessToken(): string | null {
  return accessToken
}

export function setAccessToken(token: string | null): void {
  accessToken = token
}
