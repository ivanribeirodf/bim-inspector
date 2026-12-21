import { apiRequest } from './client'

export interface Project {
  id: string
  name: string
  code: string | null
  description: string | null
  createdAt: string
  updatedAt: string
}

export interface ProjectInput {
  name: string
  code: string | null
  description: string | null
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface ListProjectsParams {
  search?: string
  page?: number
  size?: number
  sort?: string
}

const BASE = '/api/v1/projects'

export function listProjects(params: ListProjectsParams = {}, signal?: AbortSignal) {
  const query = new URLSearchParams()
  if (params.search) query.set('search', params.search)
  if (params.page !== undefined) query.set('page', String(params.page))
  if (params.size !== undefined) query.set('size', String(params.size))
  if (params.sort) query.set('sort', params.sort)
  const suffix = query.size > 0 ? `?${query}` : ''
  return apiRequest<Page<Project>>(`${BASE}${suffix}`, { signal })
}

export function getProject(id: string, signal?: AbortSignal) {
  return apiRequest<Project>(`${BASE}/${encodeURIComponent(id)}`, { signal })
}

export function createProject(input: ProjectInput) {
  return apiRequest<Project>(BASE, { method: 'POST', body: JSON.stringify(input) })
}

export function updateProject(id: string, input: ProjectInput) {
  return apiRequest<Project>(`${BASE}/${encodeURIComponent(id)}`, {
    method: 'PUT',
    body: JSON.stringify(input),
  })
}

export function deleteProject(id: string) {
  return apiRequest<void>(`${BASE}/${encodeURIComponent(id)}`, { method: 'DELETE' })
}
