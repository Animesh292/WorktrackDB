import { useLocation } from 'react-router'

export type Back = { to: string; label: string }

/** Where the person is now, to hand over with a link to an item, so that its page can lead back to the same view. */
export function useHere(): { back: Back } | undefined {
  const { pathname, search } = useLocation()
  if (/\/sprints\/\d+$/.test(pathname)) return { back: { to: pathname + search, label: 'Back to sprint' } }
  if (!pathname.endsWith('/work-items')) return undefined
  const view = new URLSearchParams(search).get('view')
  return { back: { to: pathname + search, label: `Back to ${view === 'plan' || view === 'list' ? view : 'board'}` } }
}

/** What `useHere` handed over, or the board after a link from elsewhere, such as a notification. */
export function useBack(projectId: number): Back {
  const state = useLocation().state as { back?: Back } | null
  return state?.back ?? { to: `/projects/${projectId}/work-items`, label: 'Back to work' }
}
