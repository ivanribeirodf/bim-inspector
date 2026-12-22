import { NavLink, Navigate, Route, Routes } from 'react-router'
import { HealthPage } from './pages/HealthPage'
import { ModelDetailPage } from './pages/ModelDetailPage'
import { ProjectDetailPage } from './pages/ProjectDetailPage'
import { ProjectFormPage } from './pages/ProjectFormPage'
import { ProjectListPage } from './pages/ProjectListPage'
import './App.css'

function App() {
  return (
    <main className="container">
      <header>
        <h1>BIM Inspector</h1>
        <p className="subtitle">Inspeção e controle de qualidade de modelos IFC</p>
        <nav className="main-nav">
          <NavLink to="/projetos">Projetos</NavLink>
          <NavLink to="/status">Status dos serviços</NavLink>
        </nav>
      </header>

      <Routes>
        <Route path="/" element={<Navigate to="/projetos" replace />} />
        <Route path="/projetos" element={<ProjectListPage />} />
        <Route path="/projetos/novo" element={<ProjectFormPage />} />
        <Route path="/projetos/:id" element={<ProjectDetailPage />} />
        <Route path="/projetos/:id/editar" element={<ProjectFormPage />} />
        <Route path="/modelos/:id" element={<ModelDetailPage />} />
        <Route path="/status" element={<HealthPage />} />
        <Route path="*" element={<p className="muted">Página não encontrada.</p>} />
      </Routes>
    </main>
  )
}

export default App
