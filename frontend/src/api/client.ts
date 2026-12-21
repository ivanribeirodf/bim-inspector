/** Erro da API no formato RFC 9457 (application/problem+json), como o backend responde. */
export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

interface ProblemDetail {
  title?: string
  detail?: string
  errors?: Record<string, string>
}

export async function apiRequest<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.body !== undefined) headers.set('Content-Type', 'application/json')

  const response = await fetch(path, { ...init, headers })

  if (!response.ok) {
    throw await toApiError(response)
  }
  if (response.status === 204) {
    return undefined as T
  }
  return (await response.json()) as T
}

async function toApiError(response: Response): Promise<ApiError> {
  return problemToApiError(response.status, await response.text())
}

/** Monta o ApiError a partir do corpo problem+json. Corpo vazio ou não JSON vira mensagem genérica. */
export function problemToApiError(status: number, body: string): ApiError {
  let problem: ProblemDetail = {}
  try {
    problem = JSON.parse(body) as ProblemDetail
  } catch {
    // Corpo vazio ou não JSON (por exemplo, erro do proxy).
  }
  const message = problem.detail ?? problem.title ?? defaultMessage(status)
  return new ApiError(status, message, problem.errors ?? {})
}

function defaultMessage(status: number): string {
  if (status === 413) return 'O arquivo passa do tamanho máximo aceito pelo servidor'
  return `Falha na requisição (HTTP ${status})`
}

export function errorMessage(err: unknown): string {
  if (err instanceof Error) return err.message
  return 'Erro desconhecido'
}
