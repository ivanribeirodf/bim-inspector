import { useEffect, useState } from 'react'
import { fetchHealth, type HealthResponse } from './api/health'
import './App.css'

const COMPONENT_LABELS: Record<string, string> = {
  database: 'PostgreSQL',
  storage: 'Armazenamento S3',
  bimEngine: 'BIM Engine',
}

function App() {
  const [health, setHealth] = useState<HealthResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)

  const [refreshKey, setRefreshKey] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    fetchHealth(controller.signal)
      .then((result) => {
        setHealth(result)
        setError(null)
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return
        setHealth(null)
        setError(err instanceof Error ? err.message : 'Erro desconhecido')
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })
    return () => controller.abort()
  }, [refreshKey])

  const refresh = () => {
    setLoading(true)
    setRefreshKey((key) => key + 1)
  }

  return (
    <main className="container">
      <header>
        <h1>BIM Inspector</h1>
        <p className="subtitle">Inspeção e controle de qualidade de modelos IFC</p>
      </header>

      <section className="card">
        <div className="card-header">
          <h2>Status dos serviços</h2>
          <button type="button" onClick={refresh} disabled={loading}>
            {loading ? 'Verificando…' : 'Atualizar'}
          </button>
        </div>

        {error && <p className="status down">API indisponível: {error}</p>}

        {health && (
          <ul className="services">
            <li>
              <span>API (backend)</span>
              <span className={`status ${health.status === 'UP' ? 'up' : 'degraded'}`}>
                {health.status}
              </span>
            </li>
            {Object.entries(health.components).map(([name, component]) => (
              <li key={name}>
                <span>{COMPONENT_LABELS[name] ?? name}</span>
                <span
                  className={`status ${component.status === 'UP' ? 'up' : 'down'}`}
                  title={component.details}
                >
                  {component.status}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </main>
  )
}

export default App
