import { vi } from 'vitest'

export interface RecordedCall {
  method: string
  url: string
  body: unknown
}

type Handler = (call: RecordedCall) => { status?: number; body?: unknown } | undefined

/** Substitui o fetch global por um handler e guarda as chamadas feitas. */
export function mockFetch(handler: Handler) {
  const calls: RecordedCall[] = []
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const call: RecordedCall = {
      method: init?.method ?? 'GET',
      url: String(input),
      body: typeof init?.body === 'string' ? JSON.parse(init.body) : undefined,
    }
    calls.push(call)
    const result = handler(call) ?? { status: 404, body: { title: 'Not Found' } }
    const status = result.status ?? 200
    const body = status === 204 ? null : JSON.stringify(result.body ?? {})
    return new Response(body, {
      status,
      headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchMock)
  return calls
}
