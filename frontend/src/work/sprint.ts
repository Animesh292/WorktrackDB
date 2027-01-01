import type { components } from '../api/schema'

export type Sprint = components['schemas']['SprintResponseDTO']
export type SprintState = components['schemas']['SprintState']

export const SPRINT_STATE: Record<SprintState, { label: string; tone: string }> = {
  PLANNED: { label: 'Planned', tone: 'ready' },
  ACTIVE: { label: 'Active', tone: 'in_progress' },
  COMPLETED: { label: 'Completed', tone: 'completed' },
  CANCELLED: { label: 'Cancelled', tone: 'cancelled' },
}

const DAY = 24 * 60 * 60 * 1000
const day = (date: string) => Date.parse(`${date}T00:00:00Z`) / DAY

/** Where an active sprint is in time. `today` is a local date such as 2027-01-31. */
export function timeLeft(sprint: Sprint, today: string): string | null {
  if (sprint.state !== 'ACTIVE' || !sprint.endDate) return null
  const days = day(sprint.endDate) - day(today)
  if (days < 0) return days === -1 ? 'Ended yesterday' : `Ended ${-days} days ago`
  if (days === 0) return 'Last day'
  return days === 1 ? '1 day left' : `${days} days left`
}

export function localToday(now = new Date()): string {
  return [now.getFullYear(), String(now.getMonth() + 1).padStart(2, '0'), String(now.getDate()).padStart(2, '0')].join('-')
}
