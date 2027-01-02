import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, Link, RouterProvider } from 'react-router'
import { ApiError } from './api/errors'
import { PublicLayout, SignedInLayout } from './components/layouts'
import { AuditLog } from './pages/AuditLog'
import { ChangePassword } from './pages/ChangePassword'
import { DepartmentPage } from './pages/organisation/DepartmentPage'
import { Departments } from './pages/organisation/Departments'
import { WorkspacePage } from './pages/organisation/WorkspacePage'
import { Home } from './pages/Home'
import { Login } from './pages/Login'
import { ProjectGate, ProjectLayout } from './pages/project/ProjectLayout'
import { Applications } from './pages/people/Applications'
import { Employees } from './pages/people/Employees'
import { PeopleLayout } from './pages/people/PeopleLayout'
import { ProjectHistory } from './pages/project/ProjectHistory'
import { ProjectMembers } from './pages/project/ProjectMembers'
import { ProjectOverview } from './pages/project/ProjectOverview'
import { SprintPage } from './pages/project/SprintPage'
import { Sprints } from './pages/project/Sprints'
import { WorkItemPage } from './pages/project/WorkItemPage'
import { WorkItems } from './pages/project/WorkItems'
import { Projects } from './pages/Projects'
import { Notifications } from './pages/Notifications'
import { Register } from './pages/Register'
import { Work } from './pages/Work'
import { TrackRegistration } from './pages/TrackRegistration'
import { applyTheme } from './work/theme'
import '@fontsource-variable/schibsted-grotesk/index.css'
import './styles.css'

applyTheme()

const queries = new QueryClient({
  defaultOptions: {
    queries: {
      // The backend's own answers do not change by asking again. Only connection problems and 5xx do.
      retry: (count, error) => count < 2 && !(error instanceof ApiError && error.status < 500),
    },
  },
})

const router = createBrowserRouter([
  {
    element: <PublicLayout />,
    children: [
      { path: '/login', element: <Login /> },
      { path: '/change-password', element: <ChangePassword /> },
      { path: '/register', element: <Register /> },
      { path: '/registration/:id?', element: <TrackRegistration /> },
    ],
  },
  {
    element: <SignedInLayout />,
    children: [
      { path: '/', element: <Home /> },
      { path: '/notifications', element: <Notifications /> },
      {
        path: '/people',
        element: <PeopleLayout />,
        children: [
          { index: true, element: <Applications /> },
          { path: 'employees', element: <Employees /> },
        ],
      },
      { path: '/audit-log', element: <AuditLog /> },
      { path: '/work', element: <Work /> },
      { path: '/departments', element: <Departments /> },
      { path: '/departments/:workspaceId/:deptId', element: <DepartmentPage /> },
      { path: '/workspaces/:workspaceId', element: <WorkspacePage /> },
      { path: '/projects', element: <Projects /> },
      {
        path: '/projects/:projectId',
        element: <ProjectGate />,
        children: [
          {
            element: <ProjectLayout />,
            children: [
              { index: true, element: <ProjectOverview /> },
              { path: 'work-items', element: <WorkItems /> },
              { path: 'sprints', element: <Sprints /> },
              { path: 'history', element: <ProjectHistory /> },
              { path: 'members', element: <ProjectMembers /> },
            ],
          },
          { path: 'sprints/:sprintId', element: <SprintPage /> },
          // The notifications of the backend link to this address
          { path: 'work-items/:itemId', element: <WorkItemPage /> },
        ],
      },
      { path: '*', element: <div className="wide page"><title>Page not found, WorkTrack</title><h1>Page not found</h1><p><Link to="/">Go to the start page</Link></p></div> },
    ],
  },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queries}><RouterProvider router={router} /></QueryClientProvider>
  </StrictMode>,
)
