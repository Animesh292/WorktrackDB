import { useQueryClient } from '@tanstack/react-query'
import { Navigate, NavLink, Outlet, useLocation } from 'react-router'
import { ApiError } from '../api/errors'
import { session } from '../auth/session'
import { displayName, useMe, useToken } from '../auth/useMe'
import { ErrorNote, Loading } from './ui'

export function PublicLayout() {
  return (
    <div className="public">
      <header className="brand">WorkTrack</header>
      <main><Outlet /></main>
    </div>
  )
}

/** Decides only what is shown. The backend checks every request again. */
export function SignedInLayout() {
  const token = useToken()
  const me = useMe()
  const location = useLocation()
  const queries = useQueryClient()

  if (!token) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  if (me.error instanceof ApiError && me.error.code === 'PASSWORD_CHANGE_REQUIRED') return <Navigate to="/change-password" replace />

  function signOut() {
    session.end()
    queries.clear()
  }

  return (
    <div className="shell">
      <header className="topbar">
        <NavLink to="/" className="brand">WorkTrack</NavLink>
        <nav aria-label="Main">
          <NavLink to="/" end>Home</NavLink>
          <NavLink to="/change-password">Password</NavLink>
        </nav>
        <div className="who">
          {me.data && <span>{displayName(me.data)} <span className="tag">{me.data.role}</span></span>}
          <button type="button" className="button-quiet" onClick={signOut}>Sign out</button>
        </div>
      </header>
      <main>
        {me.isPending && <Loading />}
        {me.error && <ErrorNote error={me.error} onRetry={() => void me.refetch()} />}
        {me.data && <Outlet />}
      </main>
    </div>
  )
}
