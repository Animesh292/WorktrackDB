import { useInfiniteQuery, type QueryKey } from '@tanstack/react-query'
import { Link } from 'react-router'
import { changesIn, summary, type Entry } from '../work/activity'
import { useNames } from '../work/names'
import { parseTime, timeAgo } from '../work/time'
import { ErrorNote, Loading } from './ui'

type EntryPage = { content?: Entry[]; number?: number; last?: boolean }

export function ActivityList({ projectId, queryKey, load }: { projectId: number; queryKey: QueryKey; load: (page: number) => Promise<EntryPage> }) {
  const names = useNames(projectId)
  const history = useInfiniteQuery({
    queryKey,
    queryFn: ({ pageParam }) => load(pageParam),
    initialPageParam: 0,
    getNextPageParam: (page) => (page.last === false ? (page.number ?? 0) + 1 : undefined),
  })
  // An entry written between two requests moves the others to the next page, so the same one can arrive twice
  const entries = [...new Map(history.data?.pages.flatMap((p) => p.content ?? []).map((e) => [e.id, e])).values()]
  return (
    <>
      <ErrorNote error={history.error} onRetry={() => void history.refetch()} />
      {history.isPending && <Loading />}
      {history.data && entries.length === 0 && <p>Nothing has happened yet.</p>}
      <ol className="history" aria-label="History">
        {entries.map((entry) => (
          <li key={entry.id}>
            <p>{names.inText(summary(entry))}{entry.action === 'ITEM_SPRINT_CHANGED' && entry.newValue && <> to <Link to={`/projects/${projectId}/sprints/${entry.newValue}`}>a sprint</Link></>}</p>
            {changesIn(entry).map((c) => <p key={c.field} className="change">{c.field}: <del>{c.from}</del> to <ins>{c.to}</ins></p>)}
            {entry.timestamp && <time dateTime={parseTime(entry.timestamp).toISOString()}>{timeAgo(entry.timestamp)}</time>}
          </li>
        ))}
      </ol>
      {history.hasNextPage && <button type="button" className="button-quiet" disabled={history.isFetchingNextPage} onClick={() => void history.fetchNextPage()}>Show older</button>}
    </>
  )
}
