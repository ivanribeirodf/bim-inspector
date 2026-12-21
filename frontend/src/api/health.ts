export type ComponentStatus = 'UP' | 'DOWN'

export interface HealthResponse {
  status: 'UP' | 'DEGRADED'
  service: string
  version: string
  timestamp: string
  components: Record<string, { status: ComponentStatus; details?: string }>
}

export async function fetchHealth(signal?: AbortSignal): Promise<HealthResponse> {
  const response = await fetch('/api/v1/health', { signal })
  // O backend responde 503 com o mesmo corpo quando algum componente está fora.
  if (!response.ok && response.status !== 503) {
    throw new Error(`Falha ao consultar a API (HTTP ${response.status})`)
  }
  return (await response.json()) as HealthResponse
}
