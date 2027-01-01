import type { components } from '../api/schema'
import { PROJECT_STATUS, ROLE_LABEL } from './project'
import { STATUS_LABEL } from './status'

export type Entry = components['schemas']['ActivityLogResponseDTO']
export type Change = { field: string; from: string; to: string }

const LABELS: Record<string, string> = {
  ...STATUS_LABEL, ...ROLE_LABEL, ...Object.fromEntries(Object.entries(PROJECT_STATUS).map(([key, { label }]) => [key, label])),
}
const FIELDS: Record<string, string> = {
  estimationPoints: 'Estimate', acceptanceCriteria: 'Done when', startDate: 'Start date', dueDate: 'Due date', endDate: 'Last day',
  targetEndDate: 'Target end date', actualCompletionDate: 'Completion date', parent: 'Belongs to',
}

function object(json: string | undefined): Record<string, unknown> | null {
  try {
    const value: unknown = JSON.parse(json ?? '')
    return typeof value === 'object' && value !== null && !Array.isArray(value) ? (value as Record<string, unknown>) : null
  } catch {
    return null
  }
}

const show = (value: unknown) => (value === null || value === undefined || value === '' ? 'nothing' : String(value))
const sentence = (text: string) => text.charAt(0).toUpperCase() + text.slice(1)

/** The changed values of an entry, in words. Only status and role changes and edits carry values worth showing. */
export function changesIn(entry: Entry): Change[] {
  const field = entry.action?.endsWith('_STATUS_CHANGED') ? 'Status' : entry.action?.endsWith('_ROLE_CHANGED') ? 'Role' : entry.action === 'DEPARTMENT_HEAD_CHANGED' ? 'Head' : ''
  if (field) {
    const label = (value: string | undefined) => LABELS[value ?? ''] ?? (field === 'Head' && !value ? 'nobody' : show(value))
    return [{ field, from: label(entry.oldValue), to: label(entry.newValue) }]
  }
  if (!entry.action?.endsWith('_UPDATED')) return []
  const before = object(entry.oldValue) ?? {}
  const after = object(entry.newValue) ?? {}
  return [...new Set([...Object.keys(before), ...Object.keys(after)])].map((key) => ({ field: FIELDS[key] ?? sentence(key), from: show(before[key]), to: show(after[key]) }))
}

/** A notification ends with the raw name of a status or role, such as "APP-1 is now IN_REVIEW". A sprint is often called "Sprint 1", which gives "Sprint Sprint 1". */
export function notificationTitle(title: string | undefined): string {
  return (title ?? '').replace(/\bsprint (?=sprint\b)/i, '').replace(/( is now | as )([A-Z_]+)$/, (all, words: string, value: string) => (LABELS[value] ? words + LABELS[value].toLowerCase() : all))
}

/** Without the raw status names, which the change below the sentence shows in words, and without the internal number of a sprint, which becomes a link. */
export function summary(entry: Entry): string {
  const text = (entry.description ?? '').replace(/ from [A-Z_]+ to [A-Z_]+$/, '').replace(entry.action === 'ITEM_SPRINT_CHANGED' ? / to sprint \d+$/ : /$^/, '')
  // An edit names its fields as the API does, such as "changed name, targetEndDate of the project"
  if (entry.action?.endsWith('_UPDATED')) return text.replace(/^(\S+ changed )([A-Za-z, ]+?)(?= of )/, (_, start: string, fields: string) => start + fields.split(', ').map((f) => (FIELDS[f] ?? f).toLowerCase()).join(', '))
  return entry.action === 'MEMBER_ADDED' || entry.entityType === 'SPRINT' ? notificationTitle(text) : text
}
