import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { mockFetch } from '../test/fetch'
import { ProjectFormPage } from './ProjectFormPage'

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/projetos" element={<p>Lista de projetos</p>} />
        <Route path="/projetos/novo" element={<ProjectFormPage />} />
        <Route path="/projetos/:id/editar" element={<ProjectFormPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

const saved = {
  id: 'p1',
  name: 'Edifício Aurora',
  code: 'AUR-001',
  description: 'Torre A',
  createdAt: '2026-12-21T12:00:00Z',
  updatedAt: '2026-12-21T12:00:00Z',
}

describe('ProjectFormPage', () => {
  it('cria um projeto e volta para a lista', async () => {
    const calls = mockFetch((call) => (call.method === 'POST' ? { status: 201, body: saved } : undefined))
    renderAt('/projetos/novo')

    await userEvent.type(screen.getByLabelText(/Nome/), '  Edifício Aurora ')
    await userEvent.type(screen.getByLabelText('Código'), 'AUR-001')
    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Lista de projetos')).toBeInTheDocument()
    expect(calls[0]).toEqual({
      method: 'POST',
      url: '/api/v1/projects',
      body: { name: 'Edifício Aurora', code: 'AUR-001', description: null },
    })
  })

  it('exige o nome sem chamar a API', async () => {
    const calls = mockFetch(() => undefined)
    renderAt('/projetos/novo')

    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(screen.getByText('O nome é obrigatório')).toBeInTheDocument()
    expect(screen.getByLabelText(/Nome/)).toHaveAttribute('aria-invalid', 'true')
    expect(calls).toHaveLength(0)
  })

  it('mostra o conflito de código no campo', async () => {
    mockFetch(() => ({
      status: 409,
      body: { title: 'Conflito', detail: 'Já existe um projeto com o código AUR-001' },
    }))
    renderAt('/projetos/novo')

    await userEvent.type(screen.getByLabelText(/Nome/), 'Outro')
    await userEvent.type(screen.getByLabelText('Código'), 'AUR-001')
    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Já existe um projeto com o código AUR-001')).toBeInTheDocument()
    expect(screen.getByLabelText('Código')).toHaveAttribute('aria-invalid', 'true')
  })

  it('carrega o projeto e salva a edição com PUT', async () => {
    const calls = mockFetch((call) => {
      if (call.method === 'GET') return { body: saved }
      if (call.method === 'PUT') return { body: { ...saved, name: 'Aurora II' } }
      return undefined
    })
    renderAt('/projetos/p1/editar')

    const name = await screen.findByDisplayValue('Edifício Aurora')
    expect(screen.getByLabelText('Descrição')).toHaveValue('Torre A')

    await userEvent.clear(name)
    await userEvent.type(name, 'Aurora II')
    await userEvent.clear(screen.getByLabelText('Descrição'))
    await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Lista de projetos')).toBeInTheDocument()
    expect(calls.at(-1)).toEqual({
      method: 'PUT',
      url: '/api/v1/projects/p1',
      body: { name: 'Aurora II', code: 'AUR-001', description: null },
    })
  })

  it('mostra erro quando o projeto não existe', async () => {
    mockFetch(() => ({ status: 404, body: { title: 'Recurso não encontrado', detail: 'Projeto p1 não encontrado' } }))
    renderAt('/projetos/p1/editar')

    expect(await screen.findByRole('alert')).toHaveTextContent('Projeto p1 não encontrado')
  })
})
