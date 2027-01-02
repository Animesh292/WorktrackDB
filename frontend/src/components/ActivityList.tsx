import { useInfiniteQuery, useQuery, type QueryKey } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../api/client'
import { changesIn, summary, type Entry } from '../work/activity'
import { useNames, type Names } from '../work/names'
import { istTime, parseTime } from '../work/time'
import { ErrorNote, Loading } from './ui'

type EntryPage = { content?: Entry[]; number?: number; last?: boolean }

/** What happened, in words, and the values that changed. */
export function EntryText({ entry, names }: { entry: Entry; names: Names }) {
  return (
    <>
      <p>{names.inText(summary(entry))}{entry.action === 'ITEM_SPRINT_CHANGED' && entry.newValue && <> to <SprintLink projectId={entry.projectId!} sprintId={Number(entry.newValue)} /></>}</p>
      {changesIn(entry).map((c) => <p key={c.field} className="change">{c.field}: <del>{names.inText(c.from)}</del> to <ins>{names.inText(c.to)}</ins></p>)}
    </>
  )
}

/** The history keeps only the number of a sprint. */
function SprintLink({ projectId, sprintId }: { projectId: number; sprintId: number }) {
  const sprint = useQuery({ queryKey: ['project', projectId, 'sprint-name', sprintId], queryFn: () => data(api.GET('/projects/{projectId}/sprints/{sprintId}', { params: { path: { projectId, sprintId } } })), retry: false })
  return <Link to={`/projects/${projectId}/sprints/${sprintId}`}>{sprint.data?.name ?? 'a sprint'}</Link>
}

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
            <EntryText entry={entry} names={names} />
            {entry.timestamp && <time dateTime={parseTime(entry.timestamp).toISOString()}>{istTime(entry.timestamp)}</time>}
          </li>
        ))}
      </ol>
      {history.hasNextPage && <button type="button" className="button-quiet" disabled={history.isFetchingNextPage} onClick={() => void history.fetchNextPage()}>Show older</button>}
    </>
  )
}
