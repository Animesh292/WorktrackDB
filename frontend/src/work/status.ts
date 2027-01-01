import type { components } from '../api/schema'
import type { Station } from '../components/Track'

export type WorkStatus = components['schemas']['WorkItemStatus']
type Counts = Record<string, number> | undefined

export const STATUS_LABEL: Record<WorkStatus, string> = {
  BACKLOG: 'Backlog', READY: 'Ready', IN_PROGRESS: 'In progress', IN_REVIEW: 'In review', BLOCKED: 'Blocked', COMPLETED: 'Completed', CANCELLED: 'Cancelled',
}

export const LINE: WorkStatus[] = ['BACKLOG', 'READY', 'IN_PROGRESS', 'IN_REVIEW', 'COMPLETED']
const station = (counts: Counts, status: WorkStatus): Station => ({ label: STATUS_LABEL[status], count: counts?.[status] ?? 0, tone: status.toLowerCase() })

export function workLine(counts: Counts) {
  return { stations: LINE.map((status) => station(counts, status)), siding: { ...station(counts, 'BLOCKED'), after: LINE.indexOf('IN_PROGRESS') } }
}

export function projectLine(counts: Counts): Station[] {
  return [
    { label: 'Draft', count: counts?.DRAFT ?? 0, tone: 'backlog' },
    { label: 'Active', count: counts?.ACTIVE ?? 0, tone: 'in_progress' },
    { label: 'Completed', count: counts?.COMPLETED ?? 0, tone: 'completed' },
  ]
}

const items = (n: number) => (n === 1 ? '1 item' : `${n} items`)
const are = (n: number) => (n === 1 ? 'is' : 'are')

export function movement(moving: number): string {
  return moving ? `On track, with ${items(moving)} moving` : 'Nothing is moving right now'
}

/** The one sentence a person should take away. What stands still comes before what moves. */
export function headline(blocked: number, overdue: number, otherwise: string): string {
  if (blocked && overdue) return `${items(blocked)} blocked, ${overdue} overdue`
  if (blocked) return `${items(blocked)} ${are(blocked)} blocked`
  if (overdue) return `${items(overdue)} ${are(overdue)} overdue`
  return otherwise
}
