import { describe, expect, test, vi } from 'vitest'
import { jsonResponse, networkFailure, problemResponse, stubFetch } from '../../test/fetchStub'
import { getAccessToken, setAccessToken } from './accessToken'
import { refreshAccessToken, request, setRefreshHandler } from './http'
import { ApiError } from './problem'

describe('request', () => {
  test('sends JSON with the access token and leaves out empty query values', async () => {
    setAccessToken('token-1')
    const { requests } = stubFetch(() => jsonResponse(200, { id: 1 }))

    const result = await request<{ id: number }>('/things', {
      method: 'POST',
      body: { name: 'x' },
      query: { search: 'a b', active: false, page: 0, empty: '', missing: undefined },
    })

    expect(result).toEqual({ id: 1 })
    expect(requests[0].method).toBe('POST')
    expect(requests[0].path).toBe('/api/v1/things')
    expect(requests[0].query.toString()).toBe('search=a+b&active=false&page=0')
    expect(requests[0].headers.get('Authorization')).toBe('Bearer token-1')
    expect(requests[0].headers.get('Content-Type')).toBe('application/json')
    expect(requests[0].body).toEqual({ name: 'x' })
  })

  test('sends no token for the login endpoints', async () => {
    setAccessToken('token-1')
    const { requests } = stubFetch(() => jsonResponse(204))

    await expect(request('/auth/logout', { method: 'POST', authenticated: false })).resolves.toBeUndefined()

    expect(requests[0].headers.has('Authorization')).toBe(false)
  })

  test('turns problem details into an ApiError', async () => {
    stubFetch(() => problemResponse(400, 'The request contains invalid data.', [{ field: 'name', message: 'is required' }]))

    const error = await request('/things').catch((caught: unknown) => caught)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({
      status: 400,
      message: 'The request contains invalid data.',
      problem: { errors: [{ field: 'name', message: 'is required' }] },
    })
  })

  test('accepts error responses without a body', async () => {
    stubFetch(() => new Response('<html>Bad gateway</html>', { status: 502 }))

    await expect(request('/things')).rejects.toMatchObject({ status: 502, problem: null })
  })

  test('reports an unreachable server as status 0 and passes cancellations on', async () => {
    stubFetch(networkFailure)
    await expect(request('/things')).rejects.toMatchObject({ status: 0 })

    stubFetch(() => {
      throw new DOMException('Aborted', 'AbortError')
    })
    await expect(request('/things')).rejects.toMatchObject({ name: 'AbortError' })
  })
})

describe('refresh after a 401', () => {
  test('refreshes once for concurrent requests and retries each of them once', async () => {
    setAccessToken('expired')
    const refresh = vi.fn(async () => {
      await new Promise((resolve) => setTimeout(resolve, 10))
      setAccessToken('token-2')
      return true
    })
    setRefreshHandler(refresh)
    const { requests } = stubFetch((request) =>
      request.headers.get('Authorization') === 'Bearer token-2'
        ? jsonResponse(200, request.path)
        : problemResponse(401, 'Authentication is required.'),
    )

    const results = await Promise.all([request('/a'), request('/b'), request('/c')])

    expect(results).toEqual(['/api/v1/a', '/api/v1/b', '/api/v1/c'])
    expect(refresh).toHaveBeenCalledOnce()
    expect(requests).toHaveLength(6)
  })

  test('retries only once', async () => {
    const refresh = vi.fn(async () => true)
    setRefreshHandler(refresh)
    const { requests } = stubFetch(() => problemResponse(401, 'Authentication is required.'))

    await expect(request('/a')).rejects.toMatchObject({ status: 401 })

    expect(refresh).toHaveBeenCalledOnce()
    expect(requests).toHaveLength(2)
  })

  test('gives up when the login has ended', async () => {
    setRefreshHandler(async () => false)
    const { requests } = stubFetch(() => problemResponse(401, 'Authentication is required.'))

    await expect(request('/a')).rejects.toMatchObject({ status: 401 })

    expect(requests).toHaveLength(1)
  })

  test('never refreshes for the login endpoints', async () => {
    const refresh = vi.fn(async () => true)
    setRefreshHandler(refresh)
    stubFetch(() => problemResponse(401, 'Invalid email or password.'))

    await expect(request('/auth/login', { method: 'POST', authenticated: false })).rejects.toMatchObject({
      status: 401,
    })

    expect(refresh).not.toHaveBeenCalled()
  })

  test('passes a failed refresh on to the waiting requests', async () => {
    setRefreshHandler(async () => {
      throw new ApiError(0, null)
    })
    stubFetch(() => problemResponse(401, 'Authentication is required.'))

    await expect(request('/a')).rejects.toMatchObject({ status: 0 })
    // The next refresh starts afresh
    setRefreshHandler(async () => true)
    await expect(refreshAccessToken()).resolves.toBe(true)
    expect(getAccessToken()).toBeNull()
  })
})
