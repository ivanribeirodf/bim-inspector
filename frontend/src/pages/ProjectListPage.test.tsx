import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { Project } from '../api/projects'
import { mockFetch } from '../test/fetch'
import { ProjectListPage } from './ProjectListPage'

function project(overrides: Partial<Project>): Project {
  return {
    id: 'p1',
    name: 'Edifício Aurora',
    code: 'AUR-001',
    description: null,
    createdAt: '2026-12-21T12:00:00Z',
    updatedAt: '2026-12-21T12:00:00Z',
    ...overrides,
  }
}

function page(content: Project[], totalPages = 1) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages }
}

function renderPage(path = '/projetos') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/projetos" element={<ProjectListPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('ProjectListPage', () => {
  it('lista os projetos da API', async () => {
    mockFetch(() => ({ body: page([project({}), project({ id: 'p2', name: 'Torre Boreal', code: null })]) }))

    renderPage()

    expect(await screen.findByText('Edifício Aurora')).toBeInTheDocument()
    expect(screen.getByText('Torre Boreal')).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: 'Editar' })[0]).toHaveAttribute('href', '/projetos/p1/editar')
  })

  it('mostra uma mensagem quando não há projetos', async () => {
    mockFetch(() => ({ body: page([]) }))

    renderPage()

    expect(await screen.findByText('Nenhum projeto cadastrado ainda.')).toBeInTheDocument()
  })

  it('envia a busca para a API', async () => {
    const calls = mockFetch(() => ({ body: page([project({})]) }))
    renderPage()
    await screen.findByText('Edifício Aurora')

    await userEvent.type(screen.getByRole('searchbox'), 'aur')
    await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))

    await waitFor(() => expect(calls.at(-1)?.url).toContain('search=aur'))
  })

  it('exclui um projeto depois da confirmação e recarrega a lista', async () => {
    let deleted = false
    const calls = mockFetch((call) => {
      if (call.method === 'DELETE') {
        deleted = true
        return { status: 204 }
      }
      return { body: page(deleted ? [] : [project({})]) }
    })
    renderPage()
    await screen.findByText('Edifício Aurora')

    await userEvent.click(screen.getByRole('button', { name: 'Excluir Edifício Aurora' }))
    const row = screen.getByText('Edifício Aurora').closest('tr')!
    await userEvent.click(within(row).getByRole('button', { name: 'Confirmar' }))

    expect(await screen.findByText('Nenhum projeto cadastrado ainda.')).toBeInTheDocument()
    expect(calls.find((call) => call.method === 'DELETE')?.url).toBe('/api/v1/projects/p1')
  })

  it('cancela a exclusão sem chamar a API', async () => {
    const calls = mockFetch(() => ({ body: page([project({})]) }))
    renderPage()
    await screen.findByText('Edifício Aurora')

    await userEvent.click(screen.getByRole('button', { name: 'Excluir Edifício Aurora' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.getByRole('button', { name: 'Excluir Edifício Aurora' })).toBeInTheDocument()
    expect(calls.some((call) => call.method === 'DELETE')).toBe(false)
  })

  it('mostra o erro quando a API falha', async () => {
    mockFetch(() => ({ status: 503, body: { title: 'Service Unavailable', detail: 'Banco fora do ar' } }))

    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Banco fora do ar')
  })
})
