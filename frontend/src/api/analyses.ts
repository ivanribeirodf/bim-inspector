import { apiRequest } from './client'
import type { Page } from './projects'

export type AnalysisStatus = 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED'

export interface EntityCount {
  type: string
  count: number
}

export interface ModelMetadata {
  schema: string
  schemaIdentifier: string
  header: {
    name: string | null
    timeStamp: string | null
    authors: string[]
    organizations: string[]
    preprocessorVersion: string | null
    originatingSystem: string | null
    authorization: string | null
    description: string[]
  }
  applications: { name: string | null; version: string | null; identifier: string | null; developer: string | null }[]
  authors: { person: string | null; organization: string | null }[]
  project: {
    globalId: string | null
    name: string | null
    longName: string | null
    description: string | null
    phase: string | null
  } | null
  totalEntities: number
  totalProducts: number
  productCounts: EntityCount[]
  entityCounts: EntityCount[]
}

export interface Analysis {
  id: string
  modelId: string
  status: AnalysisStatus
  requestedAt: string
  startedAt: string | null
  finishedAt: string | null
  engineVersion: string | null
  ifcopenshellVersion: string | null
  durationMs: number | null
  errorCode: string | null
  errorMessage: string | null
  metadata: ModelMetadata | null
}

export function isOpen(analysis: Analysis): boolean {
  return analysis.status === 'PENDING' || analysis.status === 'RUNNING'
}

export function requestAnalysis(modelId: string) {
  return apiRequest<Analysis>(`/api/v1/models/${encodeURIComponent(modelId)}/analyses`, { method: 'POST' })
}

export function getAnalysis(id: string, signal?: AbortSignal) {
  return apiRequest<Analysis>(`/api/v1/analyses/${encodeURIComponent(id)}`, { signal })
}

export function listAnalyses(modelId: string, signal?: AbortSignal) {
  const query = new URLSearchParams({ page: '0', size: '10' })
  return apiRequest<Page<Analysis>>(`/api/v1/models/${encodeURIComponent(modelId)}/analyses?${query}`, { signal })
}

export const STATUS_LABELS: Record<AnalysisStatus, string> = {
  PENDING: 'Na fila',
  RUNNING: 'Em análise',
  SUCCEEDED: 'Concluída',
  FAILED: 'Falhou',
}
