import type { Item } from './item'
import type { ProjectContext } from './project'
import type { WorkStatus } from './status'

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
