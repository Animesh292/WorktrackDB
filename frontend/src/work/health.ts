import type { components } from '../api/schema'
import { longDate } from './dates'

export type ProjectRow = components['schemas']['ProjectHealthDTO']
export type Health = components['schemas']['ProjectHealth']

/** Worst first, as the backend sorts. The colour is always shown together with the words. */
export const HEALTH: Record<Health, { label: string; color: string; meaning: string }> = {
  LATE: { label: 'Late', color: '#dd4127', meaning: 'The target end date has passed.' },
  BEHIND: { label: 'Behind plan', color: '#f0a81c', meaning: 'The finished share of the work is at least 20 points below the share of the time that has passed.' },
  AT_RISK: { label: 'Stuck work', color: '#9d7fe6', meaning: 'Work items are blocked or overdue.' },
  ON_TRACK: { label: 'On track', color: '#27ab7b', meaning: 'None of the above. Without dates and work items it cannot be judged better.' },
}
export const HEALTHS = Object.keys(HEALTH) as Health[]
export const NEEDS_ATTENTION: Health[] = ['LATE', 'BEHIND', 'AT_RISK']

export const percent = (part = 0, whole = 0) => (whole > 0 ? Math.round((part / whole) * 100) : 0)
const plural = (n: number, one: string) => `${n} ${one}${n === 1 ? '' : 's'}`
const days = (from: string, to: string) => Math.round((Date.parse(to) - Date.parse(from)) / 86_400_000)
const localDay = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`

/** Why a project needs attention, in the order of importance, or when it is due. */
export function reason(p: ProjectRow, now = new Date()): string {
  const today = localDay(now)
  const parts: string[] = []
  if (p.health === 'LATE' && p.targetEndDate) parts.push(`${plural(Math.max(1, days(p.targetEndDate, today)), 'day')} late`)
  if (p.health === 'BEHIND' && p.startDate && p.targetEndDate) parts.push(`${percent(days(p.startDate, today), days(p.startDate, p.targetEndDate))}% of the time gone`)
  if (p.health && p.blockedItems) parts.push(`${p.blockedItems} blocked`)
  if (p.health && p.overdueItems) parts.push(`${p.overdueItems} overdue`)
  return parts.join(', ')
}

export function dueText(p: ProjectRow): string {
  return p.targetEndDate ? longDate(p.targetEndDate) : 'No target date'
}
