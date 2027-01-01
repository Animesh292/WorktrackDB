import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes } from 'react'
import { errorMessage } from '../api/errors'

type Shared = { label: string; error?: string; hint?: string }

function FieldFrame({ id, label, error, hint, children }: Shared & { id: string; children: ReactNode }) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      {children}
      {hint && !error && <p id={`${id}-note`} className="hint">{hint}</p>}
      {error && <p id={`${id}-note`} className="field-error">{error}</p>}
    </div>
  )
}

export function Field({ label, error, hint, ...input }: Shared & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId()
  return (
    <FieldFrame id={id} label={label} error={error} hint={hint}>
      <input id={id} aria-invalid={error ? true : undefined} aria-describedby={error || hint ? `${id}-note` : undefined} {...input} />
    </FieldFrame>
  )
}

export function SelectField({ label, error, hint, children, ...select }: Shared & SelectHTMLAttributes<HTMLSelectElement>) {
  const id = useId()
  return (
    <FieldFrame id={id} label={label} error={error} hint={hint}>
      <select id={id} aria-invalid={error ? true : undefined} aria-describedby={error || hint ? `${id}-note` : undefined} {...select}>
        {children}
      </select>
    </FieldFrame>
  )
}

export function ErrorNote({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  if (!error) return null
  return (
    <div className="note note-error" role="alert">
      <span>{errorMessage(error)}</span>
      {onRetry && <button type="button" className="button-quiet" onClick={onRetry}>Try again</button>}
    </div>
  )
}

export function Loading() {
  return <p className="loading" role="status">Loading…</p>
}
