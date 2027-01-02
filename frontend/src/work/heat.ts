import { shortDate } from './dates'
import type { Item } from './item'

export type Heat = 'calm' | 'warm' | 'hot' | 'burning' | 'done'
type Urgency = 'none' | 'fine' | 'watch' | 'urgent' | 'overdue'

/** The colour of a card, always shown together with words. */
export const HEAT: Record<Heat, { label: string; meaning: string }> = {
  calm: { label: 'Calm', meaning: 'Low or medium priority, and enough time left.' },
  warm: { label: 'Warming up', meaning: 'High priority, or medium priority with the deadline coming closer than the work.' },
  hot: { label: 'Hot', meaning: 'Critical priority, or a deadline that is hard to keep.' },
  burning: { label: 'Burning', meaning: 'Important and short of time, or overdue. Look at these first.' },
  done: { label: 'Finished', meaning: 'Completed or cancelled. The deadline no longer matters.' },
}

/** How far an item in this stage usually is. Parts tell it better, when there are any. */
const STAGE = { BACKLOG: 0, READY: 0.1, IN_PROGRESS: 0.5, BLOCKED: 0.5, IN_REVIEW: 0.85, COMPLETED: 1, CANCELLED: 1 }
const SEVERITY = { LOW: 0, MEDIUM: 1, HIGH: 2, CRITICAL: 3 }
const PRESSURE: Record<Urgency, number> = { none: 0, fine: 0, watch: 1, urgent: 2, overdue: 3 }

const day = (date: string) => Date.parse(`${date.slice(0, 10)}T00:00:00Z`) / 86_400_000
const days = (n: number) => `${n} ${n === 1 ? 'day' : 'days'}`

export function progressOf(item: Item): number {
  const stage = STAGE[item.status ?? 'BACKLOG']
  return item.partsTotal && stage < STAGE.IN_REVIEW ? (item.partsDone ?? 0) / item.partsTotal : stage
}

/** The share of the time between the start, or the creation, and the deadline that is gone. Null without a deadline. */
export function timeGone(item: Item, today: string): number | null {
  if (!item.dueDate) return null
  const begin = Math.min(day(item.startDate ?? item.createdAt ?? today), day(item.dueDate))
  const length = day(item.dueDate) + 1 - begin // the last day can still be used
  return Math.min(1, Math.max(0, (day(today) - begin) / length))
}

function urgencyOf(left: number | null, behind: number, progress: number): Urgency {
  if (left === null) return 'none'
  if (left < 0) return 'overdue'
  if (progress < STAGE.IN_REVIEW && (left <= 2 || behind > 0.5)) return 'urgent'
  return left <= 2 || behind > 0.25 ? 'watch' : 'fine'
}

/** Priority, deadline and progress in one judgement. `today` is a local date such as 2027-01-31. */
export function heatOf(item: Item, today: string): { heat: Heat; progress: number; gone: number | null; text: string } {
  const progress = progressOf(item)
  const gone = timeGone(item, today)
  if (item.status === 'COMPLETED' || item.status === 'CANCELLED') return { heat: 'done', progress, gone: null, text: item.status === 'COMPLETED' ? 'Completed' : 'Cancelled' }
  const left = item.dueDate ? day(item.dueDate) - day(today) : null
  const behind = gone === null ? 0 : gone - progress
  const urgency = urgencyOf(left, behind, progress)
  const score = SEVERITY[item.priority ?? 'MEDIUM'] + PRESSURE[urgency]
  const heat = score >= 4 ? 'burning' : score === 3 ? 'hot' : score === 2 ? 'warm' : 'calm'
  const when = left === null ? 'No deadline' : left < 0 ? `${days(-left)} overdue` : left === 0 ? 'Due today' : left === 1 ? 'Due tomorrow' : left <= 14 ? `${days(left)} left` : `Due ${shortDate(item.dueDate!)}`
  return { heat, progress, gone, text: behind > 0.25 && left! >= 0 ? `${when}, behind` : when }
}
