import { describe, expect, it, vi } from 'vitest'
import { mockFetch } from '../test/fetch'
import { ApiError, apiRequest } from './client'

describe('apiRequest', () => {
  it('devolve o JSON da resposta', async () => {
    mockFetch(() => ({ body: { ok: true } }))
    await expect(apiRequest('/api/x')).resolves.toEqual({ ok: true })
  })

  it('devolve undefined em 204', async () => {
    mockFetch(() => ({ status: 204 }))
    await expect(apiRequest('/api/x', { method: 'DELETE' })).resolves.toBeUndefined()
  })

  it('converte problem+json em ApiError com erros por campo', async () => {
    mockFetch(() => ({
      status: 400,
      body: { title: 'Dados inválidos', detail: 'Campos inválidos', errors: { name: 'Obrigatório' } },
    }))

    const error = await apiRequest('/api/x').catch((err: unknown) => err)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 400, message: 'Campos inválidos', fieldErrors: { name: 'Obrigatório' } })
  })

  it('usa uma mensagem genérica quando o corpo não é JSON', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('Bad Gateway', { status: 502 })))

    await expect(apiRequest('/api/x')).rejects.toThrow('Falha na requisição (HTTP 502)')
  })
})
