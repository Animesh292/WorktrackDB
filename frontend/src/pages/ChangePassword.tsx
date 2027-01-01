import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Navigate, useNavigate } from 'react-router'
import { api } from '../api/client'
import { ApiError } from '../api/errors'
import { session } from '../auth/session'
import { useMe, useToken } from '../auth/useMe'
import { ErrorNote, Field } from '../components/ui'

export function ChangePassword() {
  const token = useToken()
  const me = useMe()
  const navigate = useNavigate()
  const queries = useQueryClient()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const required = me.error instanceof ApiError && me.error.code === 'PASSWORD_CHANGE_REQUIRED'

  const change = useMutation({
    mutationFn: () => api.POST('/login/change-password', { body: { currentPassword: current, newPassword: next } }),
    // The backend has ended every token of this account, also the one in use
    onSuccess: () => session.end('password-changed'),
  })

  if (!token) return <Navigate to="/login" replace />

  const fields = change.error instanceof ApiError ? change.error.fieldErrors : {}
  const mismatch = repeat !== '' && repeat !== next

  function submit(event: FormEvent) {
    event.preventDefault()
    if (next === repeat) change.mutate()
  }

  function signOut() {
    session.end('signed-out')
    queries.clear()
  }

  return (
    <form className="card" onSubmit={submit}>
      <title>Password, WorkTrack</title>
      <h1>{required ? 'Choose your own password' : 'Change password'}</h1>
      <p>{required ? 'You signed in with a temporary password. Choose your own before you continue.' : 'You will be signed out on every device and sign in again with the new password.'}</p>
      {Object.keys(fields).length === 0 && <ErrorNote error={change.error} />}
      <Field label="Current password" type="password" autoComplete="current-password" required error={fields.currentPassword} value={current} onChange={(e) => setCurrent(e.target.value)} />
      <Field label="New password" type="password" autoComplete="new-password" required minLength={12} maxLength={128} hint="12 to 128 characters" error={fields.newPassword} value={next} onChange={(e) => setNext(e.target.value)} />
      <Field label="Repeat new password" type="password" autoComplete="new-password" required error={mismatch ? 'The two passwords are different' : undefined} value={repeat} onChange={(e) => setRepeat(e.target.value)} />
      <button type="submit" disabled={change.isPending || mismatch}>{change.isPending ? 'Saving…' : 'Change password'}</button>
      <p className="links">
        {required ? <button type="button" className="button-quiet" onClick={signOut}>Sign out</button> : <button type="button" className="button-quiet" onClick={() => void navigate('/')}>Cancel</button>}
      </p>
    </form>
  )
}
