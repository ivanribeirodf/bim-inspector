import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import {
  STATUS_LABELS,
  getAnalysis,
  isOpen,
  listAnalyses,
  requestAnalysis,
  type Analysis,
  type EntityCount,
  type ModelMetadata,
} from '../api/analyses'
import { errorMessage } from '../api/client'
import { formatBytes, getModel, type IfcModel } from '../api/models'

const dateFormat = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'medium' })
const numberFormat = new Intl.NumberFormat('pt-BR')

/** Intervalo entre consultas enquanto a análise está na fila ou em andamento. */
export const POLL_INTERVAL_MS = 1500

interface Props {
  pollIntervalMs?: number
}

/** Dados do modelo, botão para analisar com o BIM Engine e resultado das análises. */
export function ModelDetailPage({ pollIntervalMs = POLL_INTERVAL_MS }: Props) {
  const { id = '' } = useParams()

  const [model, setModel] = useState<IfcModel | null>(null)
  const [modelError, setModelError] = useState<string | null>(null)
  const [history, setHistory] = useState<Analysis[] | null>(null)
  const [selected, setSelected] = useState<Analysis | null>(null)
  const [requesting, setRequesting] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    getModel(id, controller.signal)
      .then((result) => {
        setModel(result)
        setModelError(null)
      })
      .catch((err: unknown) => {
        if (!controller.signal.aborted) setModelError(errorMessage(err))
      })
    listAnalyses(id, controller.signal)
      .then((page) => {
        setHistory(page.content)
        setSelected((current) => current ?? page.content[0] ?? null)
      })
      .catch((err: unknown) => {
        if (!controller.signal.aborted) setActionError(errorMessage(err))
      })
    return () => controller.abort()
  }, [id])

  const replaceInHistory = useCallback((analysis: Analysis) => {
    setHistory((items) => {
      const list = items ?? []
      return list.some((item) => item.id === analysis.id)
        ? list.map((item) => (item.id === analysis.id ? analysis : item))
        : [analysis, ...list]
    })
  }, [])

  // Acompanha a análise selecionada até terminar.
  const selectedId = selected?.id
  const selectedOpen = selected !== null && isOpen(selected)
  useEffect(() => {
    if (!selectedId || !selectedOpen) return
    const controller = new AbortController()
    const timer = setTimeout(() => {
      getAnalysis(selectedId, controller.signal)
        .then((analysis) => {
          setSelected(analysis)
          replaceInHistory(analysis)
        })
        .catch((err: unknown) => {
          if (!controller.signal.aborted) setActionError(errorMessage(err))
        })
    }, pollIntervalMs)
    return () => {
      clearTimeout(timer)
      controller.abort()
    }
  }, [selected, selectedId, selectedOpen, pollIntervalMs, replaceInHistory])

  const onAnalyse = async () => {
    setRequesting(true)
    setActionError(null)
    try {
      const analysis = await requestAnalysis(id)
      setSelected(analysis)
      replaceInHistory(analysis)
    } catch (err) {
      setActionError(errorMessage(err))
    } finally {
      setRequesting(false)
    }
  }

  if (modelError) {
    return (
      <section className="card">
        <p className="status down" role="alert">
          {modelError}
        </p>
        <Link to="/projetos">Voltar para os projetos</Link>
      </section>
    )
  }

  const running = selected !== null && isOpen(selected)

  return (
    <>
      <section className="card">
        <div className="card-header">
          <div>
            {model && (
              <Link className="back-link" to={`/projetos/${model.projectId}`}>
                ← Projeto
              </Link>
            )}
            <h2>{model ? model.originalFilename : 'Carregando…'}</h2>
          </div>
          <button
            type="button"
            className="primary"
            disabled={!model || requesting || running}
            onClick={() => void onAnalyse()}
          >
            {running ? 'Analisando…' : 'Analisar modelo'}
          </button>
        </div>
        {model && (
          <dl className="project-meta">
            <dt>Esquema declarado</dt>
            <dd>{model.ifcSchema}</dd>
            <dt>Tamanho</dt>
            <dd>{formatBytes(model.sizeBytes)}</dd>
            <dt>Enviado em</dt>
            <dd>{dateFormat.format(new Date(model.uploadedAt))}</dd>
            <dt>SHA-256</dt>
            <dd className="mono small">{model.sha256}</dd>
          </dl>
        )}
        {actionError && (
          <p className="status down" role="alert">
            {actionError}
          </p>
        )}
      </section>

      {selected && <AnalysisResult analysis={selected} />}

      {history && history.length > 1 && (
        <section className="card">
          <div className="card-header">
            <h2>Análises anteriores</h2>
          </div>
          <table className="projects">
            <thead>
              <tr>
                <th>Solicitada em</th>
                <th>Situação</th>
                <th>Motor</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {history.map((item) => (
                <tr key={item.id}>
                  <td>{dateFormat.format(new Date(item.requestedAt))}</td>
                  <td>
                    <StatusBadge analysis={item} />
                  </td>
                  <td className="small">{item.engineVersion ? `BIM Engine ${item.engineVersion}` : '—'}</td>
                  <td>
                    {item.id === selected?.id ? (
                      <span className="muted small">Exibindo</span>
                    ) : (
                      <button type="button" onClick={() => setSelected(item)}>
                        Ver
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}

      {history && history.length === 0 && !selected && (
        <section className="card">
          <p className="muted">Este modelo ainda não foi analisado.</p>
        </section>
      )}
    </>
  )
}

function StatusBadge({ analysis }: { analysis: Analysis }) {
  const tone = analysis.status === 'SUCCEEDED' ? 'up' : analysis.status === 'FAILED' ? 'down' : 'degraded'
  return <span className={`status ${tone}`}>{STATUS_LABELS[analysis.status]}</span>
}

function AnalysisResult({ analysis }: { analysis: Analysis }) {
  return (
    <section className="card" aria-label="Resultado da análise">
      <div className="card-header">
        <h2>Resultado da análise</h2>
        <span role="status">
          <StatusBadge analysis={analysis} />
        </span>
      </div>
      <dl className="project-meta">
        <dt>Solicitada em</dt>
        <dd>{dateFormat.format(new Date(analysis.requestedAt))}</dd>
        {analysis.finishedAt && (
          <>
            <dt>Terminou em</dt>
            <dd>
              {dateFormat.format(new Date(analysis.finishedAt))}
              {analysis.durationMs !== null && (
                <span className="muted"> ({(analysis.durationMs / 1000).toLocaleString('pt-BR')} s)</span>
              )}
            </dd>
          </>
        )}
        {analysis.engineVersion && (
          <>
            <dt>Motor</dt>
            <dd>
              BIM Engine {analysis.engineVersion}
              {analysis.ifcopenshellVersion && `, IfcOpenShell ${analysis.ifcopenshellVersion}`}
            </dd>
          </>
        )}
      </dl>

      {isOpen(analysis) && (
        <p className="muted">O BIM Engine está abrindo o modelo. Esta página se atualiza sozinha.</p>
      )}

      {analysis.status === 'FAILED' && (
        <p className="status down" role="alert">
          {analysis.errorMessage ?? 'A análise falhou'}
          {analysis.errorCode && <span className="muted small mono">{analysis.errorCode}</span>}
        </p>
      )}

      {analysis.metadata && <MetadataView metadata={analysis.metadata} />}
    </section>
  )
}

function MetadataView({ metadata }: { metadata: ModelMetadata }) {
  const authors = metadata.authors
    .map((author) => [author.person, author.organization].filter(Boolean).join(' · '))
    .filter(Boolean)
  const headerAuthors = [...metadata.header.authors, ...metadata.header.organizations]
  const applications = metadata.applications.map((app) =>
    [app.name, app.version, app.developer && `(${app.developer})`].filter(Boolean).join(' '),
  )

  return (
    <>
      <h3>Modelo</h3>
      <dl className="project-meta">
        <dt>Esquema</dt>
        <dd>
          {metadata.schema}
          {metadata.schemaIdentifier !== metadata.schema && ` (${metadata.schemaIdentifier})`}
        </dd>
        {metadata.project && (
          <>
            <dt>Projeto IFC</dt>
            <dd>
              {[metadata.project.name, metadata.project.longName].filter(Boolean).join(' · ') || '—'}
              {metadata.project.phase && <span className="muted"> (fase {metadata.project.phase})</span>}
            </dd>
          </>
        )}
        <dt>Aplicação</dt>
        <dd>{applications.length > 0 ? applications.join('; ') : metadata.header.originatingSystem ?? '—'}</dd>
        <dt>Autoria</dt>
        <dd>{authors.length > 0 ? authors.join('; ') : headerAuthors.join('; ') || '—'}</dd>
        {metadata.header.timeStamp && (
          <>
            <dt>Exportado em</dt>
            <dd>{metadata.header.timeStamp}</dd>
          </>
        )}
        {metadata.header.preprocessorVersion && (
          <>
            <dt>Exportador</dt>
            <dd>{metadata.header.preprocessorVersion}</dd>
          </>
        )}
        <dt>Elementos</dt>
        <dd>{numberFormat.format(metadata.totalProducts)}</dd>
        <dt>Entidades no arquivo</dt>
        <dd>{numberFormat.format(metadata.totalEntities)}</dd>
      </dl>

      <h3>Elementos por classe</h3>
      {metadata.productCounts.length === 0 ? (
        <p className="muted">O modelo não tem elementos (IfcProduct).</p>
      ) : (
        <CountTable counts={metadata.productCounts} label="Elementos por classe" />
      )}

      <details className="entity-counts">
        <summary>Todas as entidades ({metadata.entityCounts.length} classes)</summary>
        <CountTable counts={metadata.entityCounts} label="Entidades por classe" />
      </details>
    </>
  )
}

function CountTable({ counts, label }: { counts: EntityCount[]; label: string }) {
  return (
    <table className="projects counts" aria-label={label}>
      <thead>
        <tr>
          <th>Classe IFC</th>
          <th className="number">Quantidade</th>
        </tr>
      </thead>
      <tbody>
        {counts.map((item) => (
          <tr key={item.type}>
            <td className="mono">{item.type}</td>
            <td className="number">{numberFormat.format(item.count)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
