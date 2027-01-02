import { useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { Bell, Building2, FolderKanban, House, KeyRound, LogOut, Monitor, Moon, PanelLeftClose, PanelLeftOpen, ScrollText, Sun, UsersRound } from 'lucide-react'
import { Link, Navigate, NavLink, Outlet, useLocation } from 'react-router'
import { ApiError } from '../api/errors'
import { session } from '../auth/session'
import { displayName, useMe, useToken, type Me } from '../auth/useMe'
import { useUnread } from '../pages/Notifications'
import { nextTheme, useTheme, type Theme } from '../work/theme'
import { Mark } from './Mark'
import { Avatar } from './Person'
import { TrackScene } from './TrackScene'
import { ErrorNote, Loading } from './ui'

export function PublicLayout() {
  return (
    <div className="public">
      <header className="poster">
        <p className="brand"><Mark />WorkTrack</p>
        <TrackScene />
        <div>
          <p className="promise">See where every piece of work stands.</p>
          <p>Projects, people and sprints on one line, from the first idea to done.</p>
        </div>
      </header>
      <main><Outlet /></main>
    </div>
  )
}

function MainMenu({ me }: { me: Me }) {
  const unread = useUnread().data?.unreadCount ?? 0
  const inDepartments = /^\/(departments|workspaces)(\/|$)/.test(useLocation().pathname)
  const leads = me.role !== 'Staff'
  return (
    <nav aria-label="Main">
      <NavLink to="/" end title="Home"><House className="icon" aria-hidden="true" /><span className="label">Home</span></NavLink>
      <NavLink to="/projects" title="Projects"><FolderKanban className="icon" aria-hidden="true" /><span className="label">Projects</span></NavLink>
      <NavLink to="/notifications" title="Notifications"><Bell className="icon" aria-hidden="true" /><span className="label">Notifications</span>{unread > 0 && <span className="badge"><span className="sr-only"> </span>{unread > 99 ? '99+' : unread}<span className="sr-only"> unread</span></span>}</NavLink>
      {leads && <p className="side-group">Organisation</p>}
      {me.role === 'Super-Admin' && <Link to="/departments" title="Departments" className={inDepartments ? 'active' : undefined} aria-current={inDepartments ? 'page' : undefined}><Building2 className="icon" aria-hidden="true" /><span className="label">Departments</span></Link>}
      {leads && <NavLink to="/people" title="People"><UsersRound className="icon" aria-hidden="true" /><span className="label">People</span></NavLink>}
      {leads && <NavLink to="/audit-log" title="Audit log"><ScrollText className="icon" aria-hidden="true" /><span className="label">Audit log</span></NavLink>}
    </nav>
  )
}

const THEME: Record<Theme, { label: string; Icon: typeof Sun }> = {
  system: { label: 'As this device', Icon: Monitor }, light: { label: 'Light', Icon: Sun }, dark: { label: 'Dark', Icon: Moon },
}

function ThemeButton() {
  const [theme, setTheme] = useTheme()
  const { label, Icon } = THEME[theme]
  return <button type="button" title={`Colours: ${label}`} onClick={() => setTheme(nextTheme(theme))}><Icon className="icon" aria-hidden="true" /><span className="label"><span className="sr-only">Colours: </span>{label}</span></button>
}

const FOLDED = 'worktrack.menu'

/** Until the person decides, the menu is folded where a board would not fit beside it. */
function useFolded(): [boolean, (folded: boolean) => void] {
  const [chosen, setChosen] = useState(() => localStorage.getItem(FOLDED))
  const [narrow, setNarrow] = useState(() => window.innerWidth < 1500)
  useEffect(() => {
    const measure = () => setNarrow(window.innerWidth < 1500)
    window.addEventListener('resize', measure)
    return () => window.removeEventListener('resize', measure)
  }, [])
  const fold = (folded: boolean) => { localStorage.setItem(FOLDED, folded ? 'folded' : 'open'); setChosen(folded ? 'folded' : 'open') }
  return [chosen ? chosen === 'folded' : narrow, fold]
}
/** Decides only what is shown. The backend checks every request again. */
export function SignedInLayout() {
  const token = useToken()
  const me = useMe()
  const location = useLocation()
  const queries = useQueryClient()
  const [folded, fold] = useFolded()

  // After an expired session the person continues where they were. After signing out, the next person starts on their own start page.
  if (!token) return <Navigate to="/login" replace state={session.notice() === 'signed-out' ? null : { from: location.pathname + location.search }} />
  if (me.error instanceof ApiError && me.error.code === 'PASSWORD_CHANGE_REQUIRED') return <Navigate to="/change-password" replace />

  function signOut() {
    session.end('signed-out')
    queries.clear()
  }

  return (
    <div className={folded ? 'shell shell-slim' : 'shell'}>
      <header className="side">
        <div className="side-top">
          <NavLink to="/" className="brand" aria-label="WorkTrack"><Mark /><span className="label">WorkTrack</span></NavLink>
          <button type="button" className="icon-button side-fold" aria-expanded={!folded} aria-label="Menu with names" title={folded ? 'Open the menu' : 'Fold the menu'} onClick={() => fold(!folded)}>{folded ? <PanelLeftOpen className="icon" aria-hidden="true" /> : <PanelLeftClose className="icon" aria-hidden="true" />}</button>
        </div>
        {me.data && <MainMenu me={me.data} />}
        <div className="side-foot">
          <ThemeButton />
          <NavLink to="/change-password" title="Password"><KeyRound className="icon" aria-hidden="true" /><span className="label">Password</span></NavLink>
        </div>
        <div className="who">
          {me.data && <><Avatar name={displayName(me.data)} /><div><strong>{displayName(me.data)}</strong><small>{me.data.role}</small></div></>}
          <button type="button" className="icon-button" aria-label="Sign out" title="Sign out" onClick={signOut}><LogOut className="icon" aria-hidden="true" /></button>
        </div>
      </header>
      <main>
        {me.isPending && <div className="wide page"><Loading /></div>}
        {me.error && <div className="wide page"><ErrorNote error={me.error} onRetry={() => void me.refetch()} /></div>}
        {me.data && <Outlet />}
      </main>
    </div>
  )
}
