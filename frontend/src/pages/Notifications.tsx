import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useNavigate, useSearchParams } from 'react-router'
import { api, data } from '../api/client'
import { ErrorNote, Loading, Pager, SelectField, usePage } from '../components/ui'
import { notificationTitle } from '../work/activity'
import { useNames } from '../work/names'
import { parseTime, timeAgo } from '../work/time'

/** The text starts with the employee id of whoever did it. The names come from the project that the notification leads to. */
function Message({ text, link }: { text: string; link: string | undefined }) {
  const names = useNames(Number(/^\/projects\/(\d+)/.exec(link ?? '')?.[1]) || undefined)
  return <span>{text.replace(/^EM\d+/, (empId) => names.of(empId))}</span>
}

/** Only addresses inside this application are followed. */
export function insideLink(link: string | undefined): string | null {
  return link && /^\/(?![/\\])/.test(link) ? link : null
}

export function useUnread() {
  return useQuery({
    queryKey: ['notifications', 'unread'],
    queryFn: () => data(api.GET('/notifications/unread-count')),
    // The backend pushes nothing. The browser pauses this while the page is not visible.
    refetchInterval: 60_000,
    refetchOnWindowFocus: true,
  })
}

export function Notifications() {
  const page = usePage()
  const navigate = useNavigate()
  const queries = useQueryClient()
  const [params, setParams] = useSearchParams()
  const unreadOnly = params.get('show') === 'unread'
  const unread = useUnread().data?.unreadCount ?? 0
  const list = useQuery({
    queryKey: ['notifications', 'list', unreadOnly, page],
    queryFn: () => data(api.GET('/notifications', { params: { query: { unreadOnly, page, size: 20 } } })),
  })
  const refresh = () => void queries.invalidateQueries({ queryKey: ['notifications'] })
  const readOne = useMutation({ mutationFn: (notificationId: number) => data(api.PATCH('/notifications/{notificationId}/read', { params: { path: { notificationId } } })), onSettled: refresh })
  const readAll = useMutation({ mutationFn: () => data(api.PATCH('/notifications/read-all')), onSettled: refresh })

  return (
    <div className="wide page">
      <title>Notifications, WorkTrack</title>
      <div className="title-row">
        <h1>Notifications</h1>
        {unread > 0 && <button type="button" className="button-quiet" disabled={readAll.isPending} onClick={() => readAll.mutate()}>Mark all as read</button>}
      </div>
      <div className="filters">
        <SelectField label="Show" value={unreadOnly ? 'unread' : ''} onChange={(e) => setParams(e.target.value ? { show: e.target.value } : {})}>
          <option value="">All</option>
          <option value="unread">Unread</option>
        </SelectField>
      </div>
      <ErrorNote error={list.error ?? readAll.error ?? readOne.error} onRetry={() => void list.refetch()} />
      {list.isPending && <Loading />}
      {list.data?.totalElements === 0 && <p>{unreadOnly ? 'You have read everything.' : 'Nothing yet. You are told here when work is assigned to you, moves, or someone mentions you.'}</p>}
      <ul className="notifications" aria-label="Notifications">
        {list.data?.content?.map((n) => {
          const link = insideLink(n.link)
          return (
            <li key={n.id} className={n.isRead ? '' : 'unread'}>
              <button type="button" onClick={() => { if (!n.isRead) readOne.mutate(n.id!); if (link) void navigate(link) }}>
                <strong>{notificationTitle(n.title)}{!n.isRead && <span className="sr-only"> (unread)</span>}</strong>
                <Message text={n.message ?? ''} link={n.link} />
                {n.createdAt && <time dateTime={parseTime(n.createdAt).toISOString()}>{timeAgo(n.createdAt)}</time>}
              </button>
            </li>
          )
        })}
      </ul>
      {list.data && <Pager data={list.data} />}
    </div>
  )
}
