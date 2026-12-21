import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError, errorMessage } from '../api/client'
import { createProject, getProject, updateProject, type ProjectInput } from '../api/projects'

interface FormState {
  name: string
  code: string
  description: string
}

const EMPTY: FormState = { name: '', code: '', description: '' }

function toInput(form: FormState): ProjectInput {
  const orNull = (value: string) => (value.trim() === '' ? null : value.trim())
  return { name: form.name.trim(), code: orNull(form.code), description: orNull(form.description) }
}

/** Cria um projeto ou, com :id na rota, edita um existente. */
export function ProjectFormPage() {
  const { id } = useParams()
  const editing = id !== undefined
  const navigate = useNavigate()

  const [form, setForm] = useState<FormState>(EMPTY)
  const [loading, setLoading] = useState(editing)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})

  useEffect(() => {
    if (!id) return
    const controller = new AbortController()
    getProject(id, controller.signal)
      .then((project) =>
        setForm({
          name: project.name,
          code: project.code ?? '',
          description: project.description ?? '',
        }),
      )
      .catch((err: unknown) => {
        if (!controller.signal.aborted) setError(errorMessage(err))
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })
    return () => controller.abort()
  }, [id])

  const set = (field: keyof FormState) => (value: string) => {
    setForm((current) => ({ ...current, [field]: value }))
    setFieldErrors((current) => {
      if (!(field in current)) return current
      const next = { ...current }
      delete next[field]
      return next
    })
  }

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault()
    if (form.name.trim() === '') {
      setFieldErrors({ name: 'O nome é obrigatório' })
      return
    }
    setSaving(true)
    setError(null)
    try {
      const input = toInput(form)
      if (id) {
        await updateProject(id, input)
      } else {
        await createProject(input)
      }
      void navigate('/projetos')
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        setFieldErrors({ code: err.message })
      } else if (err instanceof ApiError && Object.keys(err.fieldErrors).length > 0) {
        setFieldErrors(err.fieldErrors)
      } else {
        setError(errorMessage(err))
      }
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="card">
      <div className="card-header">
        <h2>{editing ? 'Editar projeto' : 'Novo projeto'}</h2>
        <Link to="/projetos">Voltar</Link>
      </div>

      {error && (
        <p className="status down" role="alert">
          {error}
        </p>
      )}

      {loading ? (
        <p className="muted">Carregando…</p>
      ) : (
        <form className="project-form" onSubmit={(event) => void onSubmit(event)} noValidate>
          <Field label="Nome" error={fieldErrors.name} required>
            {(props) => (
              <input
                {...props}
                maxLength={150}
                value={form.name}
                onChange={(event) => set('name')(event.target.value)}
              />
            )}
          </Field>
          <Field label="Código" hint="Opcional. Único entre os projetos." error={fieldErrors.code}>
            {(props) => (
              <input
                {...props}
                maxLength={50}
                value={form.code}
                onChange={(event) => set('code')(event.target.value)}
              />
            )}
          </Field>
          <Field label="Descrição" error={fieldErrors.description}>
            {(props) => (
              <textarea
                {...props}
                rows={4}
                maxLength={2000}
                value={form.description}
                onChange={(event) => set('description')(event.target.value)}
              />
            )}
          </Field>

          <div className="form-actions">
            <button type="submit" className="primary" disabled={saving}>
              {saving ? 'Salvando…' : 'Salvar'}
            </button>
          </div>
        </form>
      )}
    </section>
  )
}

interface FieldProps {
  label: string
  hint?: string
  error?: string
  required?: boolean
  children: (props: {
    id: string
    'aria-invalid': boolean
    'aria-describedby'?: string
    required?: boolean
  }) => ReactNode
}

function Field({ label, hint, error, required, children }: FieldProps) {
  const id = `field-${label.toLowerCase()}`
  const describedBy = error ? `${id}-error` : hint ? `${id}-hint` : undefined
  return (
    <div className="field">
      <label htmlFor={id}>
        {label}
        {required && <span aria-hidden="true"> *</span>}
      </label>
      {children({ id, 'aria-invalid': Boolean(error), 'aria-describedby': describedBy, required })}
      {error ? (
        <span id={`${id}-error`} className="field-error">
          {error}
        </span>
      ) : (
        hint && (
          <span id={`${id}-hint`} className="muted small">
            {hint}
          </span>
        )
      )}
    </div>
  )
}
