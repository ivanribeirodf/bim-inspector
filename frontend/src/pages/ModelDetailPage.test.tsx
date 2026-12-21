import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { Analysis } from '../api/analyses'
import type { IfcModel } from '../api/models'
import { mockFetch } from '../test/fetch'
import { ModelDetailPage } from './ModelDetailPage'

const MODEL: IfcModel = {
  id: 'm1',
  projectId: 'p1',
  originalFilename: 'aurora-arq.ifc',
  sizeBytes: 2048,
  sha256: 'a'.repeat(64),
  ifcSchema: 'IFC4',
  status: 'UPLOADED',
  uploadedAt: '2026-12-21T12:00:00Z',
}

function analysis(overrides: Partial<Analysis> = {}): Analysis {
  return {
    id: 'a1',
    modelId: 'm1',
    status: 'PENDING',
    requestedAt: '2026-12-21T12:00:00Z',
    startedAt: null,
    finishedAt: null,
    engineVersion: null,
    ifcopenshellVersion: null,
    durationMs: null,
    errorCode: null,
    errorMessage: null,
    metadata: null,
    ...overrides,
  }
}

const SUCCEEDED = analysis({
  status: 'SUCCEEDED',
  startedAt: '2026-12-21T12:00:01Z',
  finishedAt: '2026-12-21T12:00:03Z',
  engineVersion: '0.2.0',
  ifcopenshellVersion: '0.9.0.post1',
  durationMs: 1500,
  metadata: {
    schema: 'IFC4',
    schemaIdentifier: 'IFC4',
    header: {
      name: 'aurora.ifc',
      timeStamp: '2026-12-21T12:00:00',
      authors: ['Ana Souza'],
      organizations: ['Escritório'],
      preprocessorVersion: 'IfcOpenShell 0.8',
      originatingSystem: 'Ferramenta 2026',
      authorization: null,
      description: [],
    },
    applications: [{ name: 'Ferramenta Exemplo', version: '2026.1', identifier: 'F', developer: 'Fornecedor' }],
    authors: [{ person: 'Ana Souza', organization: 'Escritório Exemplo' }],
    project: { globalId: 'g', name: 'Edifício Aurora', longName: 'Torre A', description: null, phase: 'Executivo' },
    totalEntities: 1234,
    totalProducts: 6,
    productCounts: [
      { type: 'IfcWall', count: 3 },
      { type: 'IfcBuildingStorey', count: 2 },
      { type: 'IfcDoor', count: 1 },
    ],
    entityCounts: [{ type: 'IfcCartesianPoint', count: 900 }],
  },
})

function page(content: Analysis[]) {
  return { content, page: 0, size: 10, totalElements: content.length, totalPages: 1 }
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/modelos/m1']}>
      <Routes>
        <Route path="/modelos/:id" element={<ModelDetailPage pollIntervalMs={10} />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('ModelDetailPage', () => {
  it('solicita a análise, acompanha até terminar e mostra os metadados', async () => {
    let polls = 0
    const calls = mockFetch((call) => {
      if (call.url === '/api/v1/models/m1') return { body: MODEL }
      if (call.url.startsWith('/api/v1/models/m1/analyses?')) return { body: page([]) }
      if (call.method === 'POST' && call.url === '/api/v1/models/m1/analyses') {
        return { status: 202, body: analysis() }
      }
      if (call.url === '/api/v1/analyses/a1') {
        polls++
        return { body: polls < 2 ? analysis({ status: 'RUNNING' }) : SUCCEEDED }
      }
      return undefined
    })
    renderPage()
    expect(await screen.findByText('Este modelo ainda não foi analisado.')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Analisar modelo' }))

    expect(await screen.findByText('Concluída')).toBeInTheDocument()
    expect(screen.getByText('BIM Engine 0.2.0, IfcOpenShell 0.9.0.post1')).toBeInTheDocument()
    expect(screen.getByText('Ferramenta Exemplo 2026.1 (Fornecedor)')).toBeInTheDocument()
    expect(screen.getByText('Ana Souza · Escritório Exemplo')).toBeInTheDocument()
    expect(screen.getByText(/Edifício Aurora · Torre A/)).toBeInTheDocument()
    const products = screen.getByRole('table', { name: 'Elementos por classe' })
    const rows = within(products).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('IfcWall3')
    expect(rows[3]).toHaveTextContent('IfcDoor1')
    expect(screen.getByText('1.234')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Analisar modelo' })).toBeEnabled()
    expect(calls.filter((call) => call.method === 'POST')).toHaveLength(1)
    expect(polls).toBe(2)
  })

  it('mostra a última análise ao abrir a página e a mensagem de erro do motor', async () => {
    const failed = analysis({
      status: 'FAILED',
      finishedAt: '2026-12-21T12:00:03Z',
      engineVersion: '0.2.0',
      errorCode: 'INVALID_IFC',
      errorMessage: 'O IfcOpenShell não conseguiu abrir o arquivo',
    })
    mockFetch((call) => {
      if (call.url === '/api/v1/models/m1') return { body: MODEL }
      if (call.url.startsWith('/api/v1/models/m1/analyses?')) return { body: page([failed, { ...SUCCEEDED, id: 'a0' }]) }
      return undefined
    })

    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('O IfcOpenShell não conseguiu abrir o arquivo')
    expect(screen.getByText('INVALID_IFC')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Análises anteriores' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Ver' }))

    expect(await screen.findByRole('table', { name: 'Elementos por classe' })).toBeInTheDocument()
  })

  it('desativa o botão enquanto a análise está em andamento', async () => {
    mockFetch((call) => {
      if (call.url === '/api/v1/models/m1') return { body: MODEL }
      if (call.url.startsWith('/api/v1/models/m1/analyses?')) return { body: page([analysis({ status: 'RUNNING' })]) }
      if (call.url === '/api/v1/analyses/a1') return { body: analysis({ status: 'RUNNING' }) }
      return undefined
    })

    renderPage()

    expect(await screen.findByRole('button', { name: 'Analisando…' })).toBeDisabled()
    expect(screen.getByText('Em análise')).toBeInTheDocument()
  })

  it('mostra o erro quando a fila está cheia', async () => {
    mockFetch((call) => {
      if (call.url === '/api/v1/models/m1') return { body: MODEL }
      if (call.url.startsWith('/api/v1/models/m1/analyses?')) return { body: page([]) }
      if (call.method === 'POST') {
        return { status: 503, body: { title: 'Serviço ocupado', detail: 'Há análises demais na fila.' } }
      }
      return undefined
    })
    renderPage()
    await screen.findByText('Este modelo ainda não foi analisado.')

    await userEvent.click(screen.getByRole('button', { name: 'Analisar modelo' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Há análises demais na fila.')
  })

  it('mostra o erro quando o modelo não existe', async () => {
    mockFetch(() => ({ status: 404, body: { title: 'Recurso não encontrado', detail: 'Modelo m1 não encontrado' } }))

    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Modelo m1 não encontrado')
  })
})
