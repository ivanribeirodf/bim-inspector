import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { IfcModel } from '../api/models'
import { mockFetch } from '../test/fetch'
import { mockXhr } from '../test/xhr'
import { ProjectDetailPage } from './ProjectDetailPage'

const PROJECT = {
  id: 'p1',
  name: 'Edifício Aurora',
  code: 'AUR-001',
  description: 'Torre A',
  createdAt: '2026-12-21T12:00:00Z',
  updatedAt: '2026-12-21T12:00:00Z',
}

function model(overrides: Partial<IfcModel> = {}): IfcModel {
  return {
    id: 'm1',
    projectId: 'p1',
    originalFilename: 'aurora-arq.ifc',
    sizeBytes: 2 * 1024 * 1024,
    sha256: 'a'.repeat(64),
    ifcSchema: 'IFC4',
    status: 'UPLOADED',
    uploadedAt: '2026-12-21T12:00:00Z',
    ...overrides,
  }
}

function page(content: IfcModel[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/projetos/p1']}>
      <Routes>
        <Route path="/projetos/:id" element={<ProjectDetailPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('ProjectDetailPage', () => {
  it('mostra o projeto e os modelos enviados', async () => {
    mockFetch((call) =>
      call.url.includes('/models') ? { body: page([model()]) } : { body: PROJECT },
    )

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Edifício Aurora' })).toBeInTheDocument()
    expect(screen.getByText('Torre A')).toBeInTheDocument()
    expect(await screen.findByText('aurora-arq.ifc')).toBeInTheDocument()
    expect(screen.getByText('IFC4')).toBeInTheDocument()
    expect(screen.getByText('2 MB')).toBeInTheDocument()
  })

  it('envia um modelo e recarrega a lista', async () => {
    let models: IfcModel[] = []
    const calls = mockFetch((call) =>
      call.url.includes('/models') ? { body: page(models) } : { body: PROJECT },
    )
    const uploads = mockXhr(() => {
      models = [model({ originalFilename: 'novo.ifc' })]
      return { status: 201, body: models[0] }
    })
    renderPage()
    expect(await screen.findByText('Nenhum modelo enviado ainda.')).toBeInTheDocument()

    await userEvent.upload(screen.getByLabelText(/Enviar modelo/), new File(['ISO-10303-21;'], 'novo.ifc'))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar' }))

    expect(await screen.findByRole('status')).toHaveTextContent('novo.ifc enviado (IFC4')
    expect(await screen.findByRole('cell', { name: /novo\.ifc/ })).toBeInTheDocument()
    expect(uploads).toHaveLength(1)
    expect(uploads[0].url).toBe('/api/v1/projects/p1/models')
    expect(calls.filter((call) => call.url.includes('/models'))).toHaveLength(2)
  })

  it('recusa no navegador um arquivo que não é .ifc, sem enviar', async () => {
    mockFetch((call) => (call.url.includes('/models') ? { body: page([]) } : { body: PROJECT }))
    const uploads = mockXhr(() => ({ status: 201, body: model() }))
    renderPage()
    await screen.findByText('Nenhum modelo enviado ainda.')

    await userEvent.upload(screen.getByLabelText(/Enviar modelo/), new File(['x'], 'planta.pdf'), {
      applyAccept: false,
    })

    expect(screen.getByRole('alert')).toHaveTextContent('Escolha um arquivo com extensão .ifc')
    expect(screen.getByRole('button', { name: 'Enviar' })).toBeDisabled()
    expect(uploads).toHaveLength(0)
  })

  it('mostra o erro de validação do backend', async () => {
    mockFetch((call) => (call.url.includes('/models') ? { body: page([]) } : { body: PROJECT }))
    mockXhr(() => ({
      status: 400,
      body: { title: 'Requisição inválida', detail: 'O arquivo não começa com ISO-10303-21;' },
    }))
    renderPage()
    await screen.findByText('Nenhum modelo enviado ainda.')

    await userEvent.upload(screen.getByLabelText(/Enviar modelo/), new File(['%PDF'], 'falso.ifc'))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar' }))

    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent('O arquivo não começa com ISO-10303-21;'),
    )
  })

  it('mostra o erro quando o projeto não existe', async () => {
    mockFetch(() => ({ status: 404, body: { title: 'Recurso não encontrado', detail: 'Projeto p1 não encontrado' } }))

    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Projeto p1 não encontrado')
  })
})
