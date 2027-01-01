import { useQuery } from '@tanstack/react-query'
import { api, data } from '../api/client'
import type { components } from '../api/schema'
import type { WorkStatus } from './status'
import { ROLE_LABEL, type ProjectContext } from './project'

export type Item = components['schemas']['WorkItemResponseDTO']
export type ItemType = components['schemas']['WorkItemType']
export type Priority = components['schemas']['WorkItemPriority']
export type ItemUpdate = components['schemas']['UpdateWorkItemRequestDTO']

export const TYPE_LABEL: Record<ItemType, string> = {
  MISSION: 'Mission', CAPABILITY: 'Capability', USER_OUTCOME: 'User outcome', WORK_ITEM: 'Work item', ACTION_STEP: 'Action step',
  DEFECT: 'Defect', DISCOVERY: 'Discovery', ENHANCEMENT: 'Enhancement', CHECKPOINT: 'Checkpoint',
}
export const PRIORITY_LABEL: Record<Priority, string> = { CRITICAL: 'Critical', HIGH: 'High', MEDIUM: 'Medium', LOW: 'Low' }

/** What each type can belong to, as in the backend's WorkItemService.validateHierarchy. */
export const PARENT_TYPES: Record<ItemType, ItemType[]> = {
  MISSION: [],
  CAPABILITY: ['MISSION'],
  USER_OUTCOME: ['CAPABILITY', 'MISSION'],
  WORK_ITEM: ['USER_OUTCOME', 'CAPABILITY', 'MISSION'],
  ACTION_STEP: ['WORK_ITEM', 'DEFECT', 'USER_OUTCOME'],
  DEFECT: ['CAPABILITY', 'USER_OUTCOME', 'WORK_ITEM'],
  DISCOVERY: ['MISSION', 'CAPABILITY'],
  ENHANCEMENT: ['CAPABILITY', 'USER_OUTCOME'],
  CHECKPOINT: ['MISSION'],
}

/** The first step is the usual one. */
const NEXT: Record<WorkStatus, WorkStatus[]> = {
  BACKLOG: ['READY', 'IN_PROGRESS', 'CANCELLED'],
  READY: ['IN_PROGRESS', 'BACKLOG', 'CANCELLED'],
  IN_PROGRESS: ['IN_REVIEW', 'COMPLETED', 'BLOCKED', 'BACKLOG', 'CANCELLED'],
  IN_REVIEW: ['COMPLETED', 'IN_PROGRESS', 'BLOCKED', 'CANCELLED'],
  BLOCKED: ['IN_PROGRESS', 'READY', 'CANCELLED'],
  COMPLETED: ['IN_PROGRESS', 'CANCELLED'],
  CANCELLED: ['BACKLOG'],
}

type Can = ProjectContext['can']

export function canEdit(item: Item, can: Can, empId: string | undefined): boolean {
  return can('UPDATE_ANY_WORK_ITEMS') || (can('UPDATE_OWN_WORK_ITEMS') && Boolean(empId) && item.assigneeEmpId === empId)
}

/** The steps to offer. An assignee moves work up to the review; finishing, reopening and cancelling need more. */
export function nextSteps(item: Item, can: Can, empId: string | undefined): WorkStatus[] {
  const from = item.status
  if (!from || !can('CHANGE_WORK_ITEM_STATUS') || (item.assigneeEmpId !== empId && !can('UPDATE_ANY_WORK_ITEMS'))) return []
  return NEXT[from].filter((to) => {
    if ((from === 'COMPLETED' || to === 'COMPLETED') && !can('REVIEW_WORK')) return false
    return !((from === 'CANCELLED' || to === 'CANCELLED') && !can('UPDATE_ANY_WORK_ITEMS'))
  })
}

export function stepLabel(from: WorkStatus, to: WorkStatus): string {
  if (to === 'COMPLETED') return from === 'IN_REVIEW' ? 'Approve and complete' : 'Complete'
  if (to === 'CANCELLED') return 'Cancel item'
  if (to === 'BLOCKED') return 'Mark as blocked'
  if (to === 'BACKLOG') return from === 'CANCELLED' ? 'Reopen' : 'Back to backlog'
  if (to === 'IN_REVIEW') return 'Send to review'
  if (to === 'READY') return 'Mark as ready'
  return { BACKLOG: 'Start', READY: 'Start', IN_REVIEW: 'Ask for changes', BLOCKED: 'Continue', COMPLETED: 'Reopen' }[from as string] ?? 'Start'
}

export const EMPTY_ITEM = { title: '', description: '', acceptanceCriteria: '', priority: 'MEDIUM', estimationPoints: '', parentId: '', startDate: '', dueDate: '' }
export type ItemForm = typeof EMPTY_ITEM

export function formOf(item: Item): ItemForm {
  const text = (value: string | number | undefined | null) => (value === undefined || value === null ? '' : String(value))
  return {
    title: text(item.title), description: text(item.description), acceptanceCriteria: text(item.acceptanceCriteria), priority: item.priority ?? 'MEDIUM',
    estimationPoints: text(item.estimationPoints), parentId: text(item.parentId), startDate: text(item.startDate), dueDate: text(item.dueDate),
  }
}

/** Only what was changed, so that somebody else's change to another field is kept. An emptied field goes into "clear", because null means "leave unchanged". */
export function changesOf(before: ItemForm, after: ItemForm): ItemUpdate {
  const update: Record<string, unknown> = {}
  const clear: string[] = []
  for (const key of Object.keys(before) as (keyof ItemForm)[]) {
    if (before[key] === after[key]) continue
    if (after[key] === '') clear.push(key)
    else update[key] = key === 'estimationPoints' || key === 'parentId' ? Number(after[key]) : after[key]
  }
  return (clear.length ? { ...update, clear } : update) as ItemUpdate
}

/** Members who can work on items. A department administrator can also be assigned and is added by employee id only through the current value. */
export function useAssignees(projectId: number, enabled = true) {
  return useQuery({
    queryKey: ['project', projectId, 'members', 'all'],
    queryFn: () => data(api.GET('/projects/{projectId}/members', { params: { path: { projectId }, query: { size: 100 } } })),
    enabled,
  }).data?.content?.filter((m) => m.role !== 'VIEWER').map((m) => ({ empId: m.empId ?? '', role: m.role ? ROLE_LABEL[m.role] : '' })) ?? []
}
