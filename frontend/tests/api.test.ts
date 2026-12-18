import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, fetchOverview, fetchPost, fetchScript, unwrap } from '../src/api'

const envelope = <T>(data: T) => ({ code: 0, message: 'ok', data, timestamp: '2026-12-17T00:00:00Z' })
const denied = { ...envelope(null), code: 401, message: 'Authentication required' }

afterEach(() => { vi.unstubAllGlobals() })

describe('ApiResponse', () => {
  it('unwraps data including successful null responses and throws the server message', () => {
    expect(unwrap(envelope({ id: 1 }))).toEqual({ id: 1 })
    expect(unwrap(envelope(null))).toBeNull()
    expect(() => unwrap(denied)).toThrow('Authentication required')
  })

  it('keeps the server code and message on HTTP errors and business failures', async () => {
    const request = vi.fn().mockResolvedValueOnce(Response.json(denied, { status: 401 }))
      .mockResolvedValueOnce(Response.json({ ...denied, code: 400, message: 'Credential prefix' }))
    vi.stubGlobal('fetch', request)
    await expect(api('/admin/me')).rejects.toMatchObject({ code: 401, message: denied.message })
    await expect(api('/admin/scripts')).rejects.toThrow('Credential prefix')
    expect(request).toHaveBeenCalledWith('/api/v1/admin/me', expect.objectContaining({ credentials: 'same-origin' }))
  })

  it('fetches activity with the overview without probing ECS', async () => {
    const postActivity = { start: '2026-09-28', through: '2026-12-18', days: [] }
    const request = vi.fn(async () => Response.json(envelope({ postActivity })))
    vi.stubGlobal('fetch', request)
    expect((await fetchOverview()).postActivity).toEqual(postActivity)
    expect(request).toHaveBeenCalledTimes(1)
    expect(request).toHaveBeenCalledWith('/api/v1/overview', expect.any(Object))
  })

  it('visits posts each time but shares in-flight script details until a fresh overview', async () => {
    const request = vi.fn(async () => Response.json(envelope({ slug: 'demo' })))
    vi.stubGlobal('fetch', request)
    await Promise.all([fetchPost('demo'), fetchPost('demo'), fetchScript('demo'), fetchScript('demo')])
    await fetchScript('demo')
    expect(request).toHaveBeenCalledTimes(3)
    await fetchOverview()
    await fetchScript('demo')
    expect(request).toHaveBeenCalledTimes(5)
    expect(request).toHaveBeenLastCalledWith('/api/v1/scripts/demo', expect.any(Object))
  })

  it('encodes post slugs as path segments and returns the count from each visit', async () => {
    const request = vi.fn().mockResolvedValueOnce(Response.json(envelope({ viewCount: 5 })))
      .mockResolvedValueOnce(Response.json(envelope({ viewCount: 6 })))
    vi.stubGlobal('fetch', request)
    await expect(fetchPost('one/two')).resolves.toMatchObject({ viewCount: 5 })
    await expect(fetchPost('one/two')).resolves.toMatchObject({ viewCount: 6 })
    expect(request).toHaveBeenLastCalledWith('/api/v1/posts/one%2Ftwo', expect.any(Object))
  })

  it('allows retries after a script detail fails', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce(Response.json(envelope({ content: 'echo ok' }))))
    await expect(fetchScript('retry')).rejects.toThrow('offline')
    await expect(fetchScript('retry')).resolves.toEqual({ content: 'echo ok' })
  })
})
