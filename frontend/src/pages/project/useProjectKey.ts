import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api, data } from '../../api/client'
import { keyFrom } from '../../work/key'

const VALID = /^[A-Z0-9_-]{1,50}$/

/** A key that follows the name until the person types one. It is compared with the existing keys of the department while they write. */
export function useProjectKey(name: string, workspaceId: number, deptId: string) {
  const [typed, setTyped] = useState<string | null>(null)
  const wanted = typed ?? keyFrom(name)
  const [asked, setAsked] = useState(wanted)
  useEffect(() => {
    const timer = setTimeout(() => setAsked(wanted), 250)
    return () => clearTimeout(timer)
  }, [wanted])
  const placed = workspaceId > 0 && deptId !== ''
  const check = useQuery({
    queryKey: ['projects', 'key-check', workspaceId, deptId, asked],
    queryFn: () => data(api.GET('/projects/key-check', { params: { query: { workspaceId, deptId, key: asked } } })),
    enabled: placed && VALID.test(asked),
    staleTime: 0,
  })
  const answer = asked === wanted && !check.isFetching ? check.data : undefined
  const free = answer?.available
  return {
    /** What the field shows: an own key as typed, otherwise a free one */
    value: typed ?? (answer?.suggestion ?? wanted),
    own: typed !== null,
    type: (text: string) => setTyped(text.toUpperCase()),
    /** Back to the key that follows the name */
    follow: () => setTyped(null),
    placed,
    free: typed === null ? answer !== undefined : free === true,
    takenBy: typed !== null && free === false ? answer?.suggestion : undefined,
    /** While the answer is not there, nothing is sent. If the check itself fails, the backend decides when the project is created. */
    ready: !VALID.test(wanted) || check.isError || (answer !== undefined && (typed === null || free === true)),
  }
}
