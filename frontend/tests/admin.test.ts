import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { admin, login, user } from '../src/admin/client'
import { useEditor } from '../src/admin/useEditor'
import { pathname } from '../src/navigation'
import { useResource } from '../src/useResource'

vi.mock('../src/navigation', async () => {
  const { ref } = await import('vue')
  const path = ref('')
  return { pathname: path, navigate: (next: string) => { path.value = next } }
})

function success(data: unknown) {
  return Response.json({ code: 0, data, message: 'ok', timestamp: '2026-12-17T00:00:00Z' })
}

const fetchMock = vi.fn<typeof fetch>()
const account = { id: 1, username: 'test' }

beforeEach(() => {
  pathname.value = '/admin/posts'
  user.value = undefined
  vi.stubGlobal('window', { scrollTo: vi.fn() })
  vi.stubGlobal('fetch', fetchMock.mockReset())
})
afterEach(() => { vi.unstubAllGlobals() })

describe('admin session and requests', () => {
  it('redirects on 401, posts JSON credentials and restores the original page', async () => {
    fetchMock.mockResolvedValueOnce(Response.json({ code: 401, message: 'Authentication required' }, { status: 401 }))
      .mockResolvedValueOnce(success(account))
    await expect(admin('/me')).rejects.toMatchObject({ code: 401 })
    expect(pathname.value).toBe('/admin/login')
    await login('test', 'test-password')
    expect(user.value).toEqual(account)
    expect(pathname.value).toBe('/admin/posts')
    expect(fetchMock).toHaveBeenLastCalledWith('/api/v1/admin/login', expect.objectContaining({
      method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'test', password: 'test-password' }),
    }))
  })

  it('does not sign out a new session when an old request fails late', async () => {
    fetchMock.mockResolvedValueOnce(Response.json({ code: 401, message: 'expired' }, { status: 401 }))
    const pending = admin('/dashboard')
    user.value = account
    await expect(pending).rejects.toThrow('expired')
    expect(user.value).toEqual(account)
    expect(pathname.value).toBe('/admin/posts')
  })

  it('leaves multipart content type and boundary to the browser', async () => {
    const body = new FormData()
    body.append('file', new Blob(['image'], { type: 'image/png' }), 'image.png')
    fetchMock.mockResolvedValueOnce(success({ url: '/uploads/image.png' }))
    await admin('/uploads', 'POST', body)
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/v1/admin/uploads')
    expect(init?.body).toBe(body)
    expect(init?.headers).toBeUndefined()
  })
})

describe('content editing', () => {
  it('sends only writable fields, preserves edits after rejection and refreshes after a retry', async () => {
    const refresh = vi.fn(async () => {})
    const editor = useEditor('/scripts', () => ({ slug: '', content: '' }), refresh)
    fetchMock.mockResolvedValueOnce(success({ id: 42, slug: 'deploy', content: 'echo a', lineCount: 1 }))
      .mockResolvedValueOnce(Response.json({ code: 400, message: 'Credential prefix' }, { status: 400 }))
      .mockResolvedValueOnce(success({ id: 42 }))
    await editor.edit(42)
    expect(editor.draft.value).toEqual({ slug: 'deploy', content: 'echo a' })
    editor.draft.value!.content = 'echo b'
    await editor.save(editor.draft.value!)
    expect(editor.error.value).toBe('Credential prefix')
    expect(editor.draft.value?.content).toBe('echo b')
    expect(refresh).not.toHaveBeenCalled()
    await editor.save(editor.draft.value!)
    expect(fetchMock).toHaveBeenLastCalledWith('/api/v1/admin/scripts/42', expect.objectContaining({
      method: 'PUT', body: JSON.stringify({ slug: 'deploy', content: 'echo b' }),
    }))
    expect(editor.draft.value).toBeUndefined()
    expect(refresh).toHaveBeenCalledOnce()
  })

  it('ignores a stale response when status filters change quickly', async () => {
    let finishFirst!: (data: string) => void
    const first = new Promise<string>(resolve => { finishFirst = resolve })
    const load = vi.fn().mockReturnValueOnce(first).mockResolvedValueOnce('DRAFT')
    const list = useResource<string>(load)
    await list.load()
    finishFirst('PUBLISHED')
    await first
    expect(list.data.value).toBe('DRAFT')
    expect(list.loading.value).toBe(false)
  })
})
