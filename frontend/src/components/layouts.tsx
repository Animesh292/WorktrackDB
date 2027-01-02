import { useQueryClient } from '@tanstack/react-query'
import { Link, Navigate, NavLink, Outlet, useLocation } from 'react-router'
import { ApiError } from '../api/errors'
import { session } from '../auth/session'
import { displayName, useMe, useToken } from '../auth/useMe'
import { useUnread } from '../pages/Notifications'
import { TrackScene } from './TrackScene'
import { ErrorNote, Loading } from './ui'

export function PublicLayout() {
  return (
    <div className="public">
      <header className="poster">
        <p className="brand"><Mark />WorkTrack</p>
        <TrackScene />
        <p className="promise">See where every piece of work stands.</p>
      </header>
      <main><Outlet /></main>
    </div>
  )
}

function Mark() {
  return <svg className="mark" viewBox="0 0 32 32" aria-hidden="true"><path d="M2 22 H8 C15 22 13 10 20 10 H30" /><circle cx="20" cy="10" r="5" /></svg>
}

function MainMenu({ people, departments }: { people: boolean; departments: boolean }) {
  const unread = useUnread().data?.unreadCount ?? 0
  const inDepartments = /^\/(departments|workspaces)(\/|$)/.test(useLocation().pathname)
  return (
    <nav aria-label="Main">
      <NavLink to="/" end>Home</NavLink>
      <NavLink to="/projects">Projects</NavLink>
      {departments && <Link to="/departments" className={inDepartments ? 'active' : undefined} aria-current={inDepartments ? 'page' : undefined}>Departments</Link>}
      {people && <NavLink to="/people">People</NavLink>}
      {people && <NavLink to="/audit-log">Audit log</NavLink>}
      <NavLink to="/notifications">Notifications{unread > 0 && <span className="badge"><span className="sr-only"> </span>{unread > 99 ? '99+' : unread}<span className="sr-only"> unread</span></span>}</NavLink>
      <NavLink to="/change-password">Password</NavLink>
    </nav>
  )
}

/** Decides only what is shown. The backend checks every request again. */
export function SignedInLayout() {
  const token = useToken()
  const me = useMe()
  const location = useLocation()
  const queries = useQueryClient()

  // After an expired session the person continues where they were. After signing out, the next person starts on their own start page.
  if (!token) return <Navigate to="/login" replace state={session.notice() === 'signed-out' ? null : { from: location.pathname + location.search }} />
  if (me.error instanceof ApiError && me.error.code === 'PASSWORD_CHANGE_REQUIRED') return <Navigate to="/change-password" replace />

  function signOut() {
    session.end('signed-out')
    queries.clear()
  }

  return (
    <div className="shell">
      <header className="topbar">
        <NavLink to="/" className="brand"><Mark />WorkTrack</NavLink>
        {me.data && <MainMenu people={me.data.role !== 'Staff'} departments={me.data.role === 'Super-Admin'} />}
        <div className="who">
          {me.data && <span>{displayName(me.data)} <span className="tag">{me.data.role}</span></span>}
          <button type="button" className="button-quiet" onClick={signOut}>Sign out</button>
        </div>
      </header>
      <main>
        {me.isPending && <div className="wide"><Loading /></div>}
        {me.error && <div className="wide"><ErrorNote error={me.error} onRetry={() => void me.refetch()} /></div>}
        {me.data && <Outlet />}
      </main>
    </div>
  )
}
