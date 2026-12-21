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
  let problem: ProblemDetail = {}
  try {
    problem = (await response.json()) as ProblemDetail
  } catch {
    // Corpo vazio ou não JSON (por exemplo, erro do proxy).
  }
  const message = problem.detail ?? problem.title ?? `Falha na requisição (HTTP ${response.status})`
  return new ApiError(response.status, message, problem.errors ?? {})
}

export function errorMessage(err: unknown): string {
  if (err instanceof Error) return err.message
  return 'Erro desconhecido'
}
