import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, Navigate, useLocation } from 'react-router'
import { api, data } from '../api/client'
import { session } from '../auth/session'
import { useToken } from '../auth/useMe'
import { ErrorNote, Field } from '../components/ui'

export function Login() {
  const token = useToken()
  const state = useLocation().state as { from?: string } | null
  const notice = session.notice()
  const queries = useQueryClient()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  const login = useMutation({
    mutationFn: () => data(api.POST('/login', { body: { work_email: email.trim(), password } })),
    onSuccess(result) {
      // Nothing that an earlier account loaded may be shown to this one
      queries.clear()
      if (!result.token) throw new Error('Sign-in without a token')
      session.start(result.token)
    },
  })

  // The signed-in layout sends the person on to the password form when that is required
  if (token) return <Navigate to={state?.from ?? '/'} replace />

  function submit(event: FormEvent) {
    event.preventDefault()
    login.mutate()
  }

  return (
    <form className="card" onSubmit={submit}>
      <title>Sign in, WorkTrack</title>
      <h1>Sign in</h1>
      {notice === 'password-changed' && !login.error && <p className="note note-ok" role="status">Your password is changed. Sign in with the new one.</p>}
      {notice === 'expired' && !login.error && <p className="note" role="status">Your session has ended. Sign in again to continue.</p>}
      <ErrorNote error={login.error} />
      <Field label="Work email" type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />
      <Field label="Password" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
      <button type="submit" disabled={login.isPending}>{login.isPending ? 'Signing in…' : 'Sign in'}</button>
      <p className="hint">Forgot your password? Ask your administrator for a new one.</p>
      <p className="links"><Link to="/register">Register as an employee</Link><Link to="/registration">Check a registration</Link></p>
    </form>
  )
}
