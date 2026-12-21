import { describe, expect, it, vi } from 'vitest'
import { mockXhr } from '../test/xhr'
import { ApiError } from './client'
import { checkModelFile, formatBytes, MAX_MODEL_SIZE_BYTES, uploadModel } from './models'

function fileOfSize(name: string, size: number) {
  const file = new File(['x'], name)
  Object.defineProperty(file, 'size', { value: size })
  return file
}

describe('checkModelFile', () => {
  it('aceita .ifc dentro do limite, sem diferenciar maiúsculas', () => {
    expect(checkModelFile(fileOfSize('Aurora.IFC', 1024))).toBeNull()
  })

  it('recusa outras extensões, arquivos vazios e acima do limite', () => {
    expect(checkModelFile(fileOfSize('planta.pdf', 10))).toContain('.ifc')
    expect(checkModelFile(fileOfSize('modelo.ifczip', 10))).toContain('.ifczip')
    expect(checkModelFile(fileOfSize('modelo.ifc', 0))).toBe('O arquivo está vazio')
    expect(checkModelFile(fileOfSize('modelo.ifc', MAX_MODEL_SIZE_BYTES + 1))).toContain('limite')
  })
})

describe('formatBytes', () => {
  it('formata em unidades legíveis', () => {
    expect(formatBytes(512)).toBe('512 B')
    expect(formatBytes(1536)).toBe('1,5 KB')
    expect(formatBytes(500 * 1024 * 1024)).toBe('500 MB')
  })
})

describe('uploadModel', () => {
  it('envia o arquivo no campo file e informa o progresso', async () => {
    const uploads = mockXhr(() => ({ status: 201, body: { id: 'm1', originalFilename: 'a.ifc' } }))
    const onProgress = vi.fn()
    const file = new File(['ISO-10303-21;'], 'a.ifc')

    const model = await uploadModel('p1', file, { onProgress })

    expect(model).toMatchObject({ id: 'm1' })
    expect(uploads[0].method).toBe('POST')
    expect(uploads[0].url).toBe('/api/v1/projects/p1/models')
    expect(uploads[0].body?.get('file')).toBe(file)
    expect(onProgress).toHaveBeenLastCalledWith(1)
  })

  it('converte o problem+json do backend em ApiError', async () => {
    mockXhr(() => ({ status: 400, body: { title: 'Requisição inválida', detail: 'Não é IFC' } }))

    const error = await uploadModel('p1', new File(['x'], 'a.ifc')).catch((err: unknown) => err)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 400, message: 'Não é IFC' })
  })
})
