import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, Link, RouterProvider } from 'react-router'
import { ApiError } from './api/errors'
import { PublicLayout, SignedInLayout } from './components/layouts'
import { ChangePassword } from './pages/ChangePassword'
import { Home } from './pages/Home'
import { Login } from './pages/Login'
import { ProjectLayout } from './pages/project/ProjectLayout'
import { ProjectMembers } from './pages/project/ProjectMembers'
import { ProjectOverview } from './pages/project/ProjectOverview'
import { Projects } from './pages/Projects'
import { Register } from './pages/Register'
import { TrackRegistration } from './pages/TrackRegistration'
import '@fontsource-variable/archivo/standard.css'
import './styles.css'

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
      { path: '/projects', element: <Projects /> },
      {
        path: '/projects/:projectId',
        element: <ProjectLayout />,
        children: [
          { index: true, element: <ProjectOverview /> },
          { path: 'members', element: <ProjectMembers /> },
        ],
      },
      { path: '*', element: <div className="wide page"><h1>Page not found</h1><p><Link to="/">Go to the start page</Link></p></div> },
    ],
  },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queries}><RouterProvider router={router} /></QueryClientProvider>
  </StrictMode>,
)
