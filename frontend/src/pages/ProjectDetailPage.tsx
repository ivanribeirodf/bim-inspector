import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { errorMessage } from '../api/client'
import {
  checkModelFile,
  formatBytes,
  listModels,
  uploadModel,
  type IfcModel,
} from '../api/models'
import { getProject, type Page, type Project } from '../api/projects'

const dateFormat = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

/** Dados do projeto, envio de modelos IFC e lista dos modelos já enviados. */
export function ProjectDetailPage() {
  const { id = '' } = useParams()

  const [project, setProject] = useState<Project | null>(null)
  const [projectError, setProjectError] = useState<string | null>(null)

  const [models, setModels] = useState<Page<IfcModel> | null>(null)
  const [modelsError, setModelsError] = useState<string | null>(null)
  const [page, setPage] = useState(0)
  const [reloadKey, setReloadKey] = useState(0)

  const fileInput = useRef<HTMLInputElement>(null)
  const uploadController = useRef<AbortController | null>(null)
  const [file, setFile] = useState<File | null>(null)
  const [fileError, setFileError] = useState<string | null>(null)
  const [progress, setProgress] = useState<number | null>(null)
  const [uploaded, setUploaded] = useState<IfcModel | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    getProject(id, controller.signal)
      .then((result) => {
        setProject(result)
        setProjectError(null)
      })
      .catch((err: unknown) => {
        if (!controller.signal.aborted) setProjectError(errorMessage(err))
      })
    return () => controller.abort()
  }, [id])

  useEffect(() => {
    const controller = new AbortController()
    listModels(id, page, controller.signal)
      .then((result) => {
        setModels(result)
        setModelsError(null)
      })
      .catch((err: unknown) => {
        if (!controller.signal.aborted) setModelsError(errorMessage(err))
      })
    return () => controller.abort()
  }, [id, page, reloadKey])

  // Cancela um envio em andamento ao sair da página.
  useEffect(() => () => uploadController.current?.abort(), [])

  const uploading = progress !== null

  const onChooseFile = (chosen: File | null) => {
    setUploaded(null)
    setFile(chosen)
    setFileError(chosen ? checkModelFile(chosen) : null)
  }

  const onUpload = async (event: FormEvent) => {
    event.preventDefault()
    if (!file) {
      setFileError('Escolha um arquivo .ifc')
      return
    }
    const problem = checkModelFile(file)
    if (problem) {
      setFileError(problem)
      return
    }
    const controller = new AbortController()
    uploadController.current = controller
    setFileError(null)
    setProgress(0)
    try {
      const model = await uploadModel(id, file, { onProgress: setProgress, signal: controller.signal })
      setUploaded(model)
      setFile(null)
      if (fileInput.current) fileInput.current.value = ''
      if (page === 0) {
        setReloadKey((key) => key + 1)
      } else {
        setPage(0)
      }
    } catch (err) {
      if (!controller.signal.aborted) setFileError(errorMessage(err))
    } finally {
      uploadController.current = null
      setProgress(null)
    }
  }

  if (projectError) {
    return (
      <section className="card">
        <p className="status down" role="alert">
          {projectError}
        </p>
        <Link to="/projetos">Voltar para os projetos</Link>
      </section>
    )
  }

  return (
    <>
      <section className="card">
        <div className="card-header">
          <div>
            <Link className="back-link" to="/projetos">
              ← Projetos
            </Link>
            <h2>{project ? project.name : 'Carregando…'}</h2>
          </div>
          {project && (
            <Link className="button" to={`/projetos/${project.id}/editar`}>
              Editar
            </Link>
          )}
        </div>
        {project && (
          <dl className="project-meta">
            <dt>Código</dt>
            <dd>{project.code ?? '—'}</dd>
            {project.description && (
              <>
                <dt>Descrição</dt>
                <dd>{project.description}</dd>
              </>
            )}
          </dl>
        )}
      </section>

      <section className="card">
        <div className="card-header">
          <h2>Modelos IFC</h2>
        </div>

        <form className="upload" onSubmit={(event) => void onUpload(event)}>
          <label htmlFor="model-file">Enviar modelo (.ifc, até {formatBytes(500 * 1024 * 1024)})</label>
          <div className="upload-row">
            <input
              id="model-file"
              ref={fileInput}
              type="file"
              accept=".ifc"
              disabled={uploading}
              aria-invalid={fileError !== null}
              aria-describedby={fileError ? 'model-file-error' : undefined}
              onChange={(event) => onChooseFile(event.target.files?.[0] ?? null)}
            />
            {uploading ? (
              <button type="button" onClick={() => uploadController.current?.abort()}>
                Cancelar
              </button>
            ) : (
              <button type="submit" className="primary" disabled={!file || fileError !== null}>
                Enviar
              </button>
            )}
          </div>
          {progress !== null && (
            <div className="upload-progress">
              <progress max={1} value={progress} aria-label="Progresso do envio" />
              <span className="small">
                {progress < 1 ? `Enviando… ${Math.round(progress * 100)}%` : 'Validando e armazenando…'}
              </span>
            </div>
          )}
          {fileError && (
            <p id="model-file-error" className="field-error" role="alert">
              {fileError}
            </p>
          )}
          {uploaded && (
            <p className="status up" role="status">
              {uploaded.originalFilename} enviado ({uploaded.ifcSchema}, {formatBytes(uploaded.sizeBytes)}).
            </p>
          )}
        </form>

        {modelsError && (
          <p className="status down" role="alert">
            {modelsError}
          </p>
        )}

        {!models && !modelsError && <p className="muted">Carregando…</p>}

        {models && models.content.length === 0 && (
          <p className="muted">Nenhum modelo enviado ainda.</p>
        )}

        {models && models.content.length > 0 && (
          <table className="projects models">
            <thead>
              <tr>
                <th>Arquivo</th>
                <th>Esquema</th>
                <th>Tamanho</th>
                <th>Enviado em</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {models.content.map((model) => (
                <tr key={model.id}>
                  <td>
                    <Link className="project-name" to={`/modelos/${model.id}`}>
                      {model.originalFilename}
                    </Link>
                    <span className="muted small mono" title={`SHA-256 ${model.sha256}`}>
                      SHA-256 {model.sha256.slice(0, 12)}…
                    </span>
                  </td>
                  <td>{model.ifcSchema}</td>
                  <td>{formatBytes(model.sizeBytes)}</td>
                  <td>{dateFormat.format(new Date(model.uploadedAt))}</td>
                  <td>
                    <Link className="button" to={`/modelos/${model.id}`}>
                      Analisar
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}

        {models && models.totalPages > 1 && (
          <nav className="pagination" aria-label="Paginação dos modelos">
            <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>
              Anterior
            </button>
            <span>
              Página {models.page + 1} de {models.totalPages}
            </span>
            <button type="button" disabled={page + 1 >= models.totalPages} onClick={() => setPage(page + 1)}>
              Próxima
            </button>
          </nav>
        )}
      </section>
    </>
  )
}
