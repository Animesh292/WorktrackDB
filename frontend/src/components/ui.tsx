import { useEffect, useId, useRef, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react'
import { X } from 'lucide-react'
import { useSearchParams } from 'react-router'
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

/** One or two sentences below a heading: what this part is for. */
export function Intro({ children }: { children: ReactNode }) {
  return <p className="lead intro">{children}</p>
}

export function Loading() {
  return <div className="loading" role="status"><span className="sr-only">Loading…</span><i /><i /><i /></div>
}

export function TextField({ label, error, hint, ...area }: Shared & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const id = useId()
  return (
    <FieldFrame id={id} label={label} error={error} hint={hint}>
      <textarea id={id} rows={4} aria-invalid={error ? true : undefined} aria-describedby={error || hint ? `${id}-note` : undefined} {...area} />
    </FieldFrame>
  )
}

/** The browser's own dialog: it keeps the focus inside and closes with Escape. Without `onClose` only a button inside can close it. */
export function Dialog({ title, onClose, wide, children }: { title: string; onClose?: () => void; wide?: boolean; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const id = useId()
  useEffect(() => {
    const dialog = ref.current
    dialog?.showModal()
    return () => dialog?.close()
  }, [])
  // Chrome closes a dialog on the second Escape, whatever the page says
  function closedByBrowser() {
    const dialog = ref.current
    if (!dialog || dialog.open) return
    if (onClose) onClose()
    else dialog.showModal()
  }
  return (
    <dialog ref={ref} className={wide ? 'dialog-wide' : undefined} aria-labelledby={id} onCancel={(e) => { e.preventDefault(); onClose?.() }} onClose={closedByBrowser}>
      <h2 id={id}>{title}</h2>
      {children}
      {/* Last in the document, so that a form begins with its first field */}
      {onClose && <button type="button" className="dialog-close" aria-label="Dismiss" title="Close" onClick={onClose}><X className="icon" aria-hidden="true" /></button>}
    </dialog>
  )
}

/** The page number is part of the address, so that reload and back keep the place. */
export function usePage() {
  const [params] = useSearchParams()
  const page = Number(params.get('page') ?? 1)
  return Number.isInteger(page) && page > 0 ? page - 1 : 0
}

export function Pager({ data }: { data: { number?: number; totalPages?: number } }) {
  const [params, setParams] = useSearchParams()
  const page = data.number ?? 0
  const pages = data.totalPages ?? 1
  if (pages < 2 && page === 0) return null
  const go = (next: number) => {
    const copy = new URLSearchParams(params)
    copy.set('page', String(next + 1))
    setParams(copy)
  }
  return (
    <nav className="pager" aria-label="Pages">
      <button type="button" className="button-quiet" disabled={page === 0} onClick={() => go(Math.min(page, pages) - 1)}>Previous</button>
      <span>Page {page + 1} of {pages}</span>
      <button type="button" className="button-quiet" disabled={page + 1 >= pages} onClick={() => go(page + 1)}>Next</button>
    </nav>
  )
}
