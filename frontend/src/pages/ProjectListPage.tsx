import { useEffect, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { errorMessage } from '../api/client'
import { deleteProject, listProjects, type Page, type Project } from '../api/projects'

const PAGE_SIZE = 20

const dateFormat = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

export function ProjectListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const search = searchParams.get('busca') ?? ''
  const page = Math.max(0, Number(searchParams.get('pagina') ?? '1') - 1) || 0

  const [data, setData] = useState<Page<Project> | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [reloadKey, setReloadKey] = useState(0)
  const [searchInput, setSearchInput] = useState(search)
  const [confirmingId, setConfirmingId] = useState<string | null>(null)
  const [deletingId, setDeletingId] = useState<string | null>(null)
  // A lista está carregando enquanto a última resposta recebida não é da consulta atual.
  const requestKey = `${search}|${page}|${reloadKey}`
  const [loadedKey, setLoadedKey] = useState<string | null>(null)
  const loading = loadedKey !== requestKey

  useEffect(() => {
    const controller = new AbortController()
    listProjects({ search, page, size: PAGE_SIZE }, controller.signal)
      .then((result) => {
        setData(result)
        setError(null)
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return
        setError(errorMessage(err))
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoadedKey(requestKey)
      })
    return () => controller.abort()
  }, [search, page, requestKey])

  const goTo = (nextSearch: string, nextPage: number) => {
    const params = new URLSearchParams()
    if (nextSearch) params.set('busca', nextSearch)
    if (nextPage > 0) params.set('pagina', String(nextPage + 1))
    setSearchParams(params)
  }

  const onSearch = (event: FormEvent) => {
    event.preventDefault()
    goTo(searchInput.trim(), 0)
  }

  const onDelete = async (project: Project) => {
    setDeletingId(project.id)
    try {
      await deleteProject(project.id)
      setConfirmingId(null)
      // Se a página ficou vazia, volta uma.
      if (data && data.content.length === 1 && page > 0) {
        goTo(search, page - 1)
      } else {
        setReloadKey((key) => key + 1)
      }
    } catch (err) {
      setError(`Não foi possível excluir "${project.name}": ${errorMessage(err)}`)
    } finally {
      setDeletingId(null)
    }
  }

  return (
    <section className="card">
      <div className="card-header">
        <h2>Projetos</h2>
        <Link className="button primary" to="/projetos/novo">
          Novo projeto
        </Link>
      </div>

      <form className="search" role="search" onSubmit={onSearch}>
        <input
          type="search"
          aria-label="Buscar por nome ou código"
          placeholder="Buscar por nome ou código"
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
        />
        <button type="submit">Buscar</button>
      </form>

      {error && (
        <p className="status down" role="alert">
          {error}
        </p>
      )}

      {loading && !data && <p className="muted">Carregando…</p>}

      {data && data.content.length === 0 && !loading && (
        <p className="muted">
          {search ? `Nenhum projeto encontrado para "${search}".` : 'Nenhum projeto cadastrado ainda.'}
        </p>
      )}

      {data && data.content.length > 0 && (
        <table className="projects">
          <thead>
            <tr>
              <th>Nome</th>
              <th>Código</th>
              <th>Atualizado em</th>
              <th aria-label="Ações" />
            </tr>
          </thead>
          <tbody>
            {data.content.map((project) => (
              <tr key={project.id}>
                <td>
                  <Link className="project-name" to={`/projetos/${project.id}`}>
                    {project.name}
                  </Link>
                  {project.description && <span className="muted small">{project.description}</span>}
                </td>
                <td>{project.code ?? '—'}</td>
                <td>{dateFormat.format(new Date(project.updatedAt))}</td>
                <td>
                  <div className="actions">
                  {confirmingId === project.id ? (
                    <>
                      <span className="small">Excluir?</span>
                      <button
                        type="button"
                        className="danger"
                        disabled={deletingId === project.id}
                        onClick={() => void onDelete(project)}
                      >
                        {deletingId === project.id ? 'Excluindo…' : 'Confirmar'}
                      </button>
                      <button type="button" onClick={() => setConfirmingId(null)}>
                        Cancelar
                      </button>
                    </>
                  ) : (
                    <>
                      <Link className="button" to={`/projetos/${project.id}/editar`}>
                        Editar
                      </Link>
                      <button
                        type="button"
                        aria-label={`Excluir ${project.name}`}
                        onClick={() => setConfirmingId(project.id)}
                      >
                        Excluir
                      </button>
                    </>
                  )}
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {data && data.totalPages > 1 && (
        <nav className="pagination" aria-label="Paginação">
          <button type="button" disabled={page === 0} onClick={() => goTo(search, page - 1)}>
            Anterior
          </button>
          <span>
            Página {data.page + 1} de {data.totalPages}
          </span>
          <button
            type="button"
            disabled={page + 1 >= data.totalPages}
            onClick={() => goTo(search, page + 1)}
          >
            Próxima
          </button>
        </nav>
      )}
    </section>
  )
}
