import { API_BASE } from '../config'
import { getAccessToken } from './accessToken'
import { ApiError, type ProblemDetail } from './problem'

type QueryValue = string | number | boolean | null | undefined

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  /** Sent as JSON. */
  body?: unknown
  /** Empty, null and undefined values are left out. */
  query?: Record<string, QueryValue>
  signal?: AbortSignal
  /**
   * Sends the access token and, after a 401, refreshes it once and retries the request once. Defaults to true;
   * false for the login endpoints, which use the refresh token cookie instead.
   */
  authenticated?: boolean
}

/** Resolves to true when a new access token is available, false when the login has ended. */
type RefreshHandler = () => Promise<boolean>

let refreshHandler: RefreshHandler = async () => false
let refreshing: Promise<boolean> | null = null

/** Sets how the access token is refreshed. A refresh still running is forgotten (between tests). */
export function setRefreshHandler(handler: RefreshHandler): void {
  refreshHandler = handler
  refreshing = null
}

/**
 * Refreshes the access token. Only one refresh runs at a time: callers that arrive while it runs share its result,
 * because every refresh replaces the refresh token cookie.
 */
export function refreshAccessToken(): Promise<boolean> {
  if (!refreshing) {
    refreshing = refreshHandler().finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

/** Calls the backend API. Throws {@link ApiError} for error responses and unreachable servers. */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const authenticated = options.authenticated ?? true
  const response = await send(path, options, authenticated)
  if (response.status === 401 && authenticated && (await refreshAccessToken())) {
    return read<T>(await send(path, options, authenticated))
  }
  return read<T>(response)
}

async function send(path: string, options: RequestOptions, authenticated: boolean): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json, application/problem+json' }
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  const token = getAccessToken()
  if (authenticated && token) {
    headers.Authorization = `Bearer ${token}`
  }
  try {
    return await fetch(url(path, options.query), {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      credentials: 'same-origin',
      signal: options.signal,
    })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw error
    }
    throw new ApiError(0, null)
  }
}

function url(path: string, query: Record<string, QueryValue> = {}): string {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== '') {
      params.set(name, String(value))
    }
  }
  const search = params.toString()
  return `${API_BASE}${path}${search ? `?${search}` : ''}`
}

async function read<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw new ApiError(response.status, await readProblem(response))
  }
  const text = response.status === 204 ? '' : await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}

async function readProblem(response: Response): Promise<ProblemDetail | null> {
  try {
    const body: unknown = await response.json()
    return typeof body === 'object' && body !== null ? (body as ProblemDetail) : null
  } catch {
    return null
  }
}
