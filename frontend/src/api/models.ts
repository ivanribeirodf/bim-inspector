import { ApiError, apiRequest, problemToApiError } from './client'
import type { Page } from './projects'

export interface IfcModel {
  id: string
  projectId: string
  originalFilename: string
  sizeBytes: number
  sha256: string
  ifcSchema: string
  status: 'UPLOADED'
  uploadedAt: string
}

/** Mesmo limite do backend (UPLOAD_MAX_FILE_SIZE) e do nginx (client_max_body_size). */
export const MAX_MODEL_SIZE_BYTES = 500 * 1024 * 1024

export function listModels(projectId: string, page = 0, signal?: AbortSignal) {
  const query = new URLSearchParams({ page: String(page), size: '20' })
  return apiRequest<Page<IfcModel>>(`/api/v1/projects/${encodeURIComponent(projectId)}/models?${query}`, {
    signal,
  })
}

export function getModel(id: string, signal?: AbortSignal) {
  return apiRequest<IfcModel>(`/api/v1/models/${encodeURIComponent(id)}`, { signal })
}

/**
 * Confere no navegador o que dá para conferir antes de enviar: extensão e tamanho.
 * O conteúdo (cabeçalho ISO-10303-21) é validado pelo backend.
 */
export function checkModelFile(file: File): string | null {
  const name = file.name.toLowerCase()
  if (name.endsWith('.ifczip') || name.endsWith('.ifcxml')) {
    return 'Ainda não aceitamos .ifczip nem .ifcxml. Envie o modelo em .ifc.'
  }
  if (!name.endsWith('.ifc')) return 'Escolha um arquivo com extensão .ifc'
  if (file.size === 0) return 'O arquivo está vazio'
  if (file.size > MAX_MODEL_SIZE_BYTES) {
    return `O arquivo tem ${formatBytes(file.size)} e o limite é ${formatBytes(MAX_MODEL_SIZE_BYTES)}`
  }
  return null
}

export interface UploadOptions {
  /** Fração enviada, de 0 a 1. */
  onProgress?: (fraction: number) => void
  signal?: AbortSignal
}

/** Envia o modelo com XMLHttpRequest, que, ao contrário do fetch, informa o progresso do upload. */
export function uploadModel(projectId: string, file: File, options: UploadOptions = {}): Promise<IfcModel> {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    xhr.open('POST', `/api/v1/projects/${encodeURIComponent(projectId)}/models`)
    xhr.setRequestHeader('Accept', 'application/json')

    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable && options.onProgress) options.onProgress(event.loaded / event.total)
    }
    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        resolve(JSON.parse(xhr.responseText) as IfcModel)
      } else {
        reject(problemToApiError(xhr.status, xhr.responseText))
      }
    }
    xhr.onerror = () => reject(new ApiError(0, 'Falha de rede durante o envio. Tente de novo.'))
    xhr.onabort = () => reject(new DOMException('Envio cancelado', 'AbortError'))

    if (options.signal) {
      if (options.signal.aborted) {
        reject(new DOMException('Envio cancelado', 'AbortError'))
        return
      }
      options.signal.addEventListener('abort', () => xhr.abort(), { once: true })
    }

    const form = new FormData()
    form.append('file', file)
    xhr.send(form)
  })
}

export function formatBytes(bytes: number): string {
  const units = ['B', 'KB', 'MB', 'GB']
  let value = bytes
  let unit = 0
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024
    unit++
  }
  const digits = unit === 0 || value >= 100 ? 0 : 1
  return `${value.toLocaleString('pt-BR', { maximumFractionDigits: digits })} ${units[unit]}`
}
