import { vi } from 'vitest'

export interface RecordedRequest {
  method: string
  path: string
  query: URLSearchParams
  headers: Headers
  body: unknown
}

type Handler = (request: RecordedRequest) => Response | Promise<Response>

/** Replaces `fetch` for one test and records every request. */
export function stubFetch(handler: Handler) {
  const requests: RecordedRequest[] = []
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = new URL(String(input), 'http://localhost')
    const request: RecordedRequest = {
      method: init?.method ?? 'GET',
      path: url.pathname,
      query: url.searchParams,
      headers: new Headers(init?.headers),
      body: typeof init?.body === 'string' ? JSON.parse(init.body) : undefined,
    }
    requests.push(request)
    return handler(request)
  })
  vi.stubGlobal('fetch', fetchMock)
  return { requests, fetchMock }
}

export function jsonResponse(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

export function problemResponse(
  status: number,
  detail: string,
  errors?: { field: string; message: string }[],
): Response {
  return new Response(JSON.stringify({ title: 'Error', status, detail, errors }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

export function networkFailure(): never {
  throw new TypeError('Failed to fetch')
}

/** The 409 for a stale `version`: someone else saved the item first. */
export function staleVersionResponse(): Response {
  return new Response(
    JSON.stringify({
      type: 'urn:techgauge:problem:stale-version',
      title: 'Conflict',
      status: 409,
      detail: 'The record was changed by someone else. Reload it and try again.',
    }),
    { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
  )
}
