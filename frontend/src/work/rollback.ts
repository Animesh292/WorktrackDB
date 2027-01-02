import type { components } from '../api/schema'
import type { Entry } from './activity'

export type Rollback = components['schemas']['RollbackDTO']

/** What happens when an action is rolled back. Edits and status changes also list the values that come back. */
const EFFECT: Record<string, string> = {
  PROJECT_CREATED: 'The project becomes cancelled. It is not deleted.',
  PROJECT_UPDATED: 'The earlier details of the project come back.',
  PROJECT_STATUS_CHANGED: 'The project gets its earlier status back.',
  MEMBER_ADDED: 'The person is removed from the project.',
  MEMBER_REMOVED: 'The person is a member of the project again, with the same role.',
  MEMBER_ROLE_CHANGED: 'The person gets the earlier role in the project back.',
  ITEM_CREATED: 'The work item becomes cancelled. It is not deleted.',
  ITEM_UPDATED: 'The earlier details of the work item come back.',
  ITEM_STATUS_CHANGED: 'The work item gets its earlier status back.',
  ITEM_ASSIGNED: 'The work item goes back to the person who had it before, or to nobody.',
  ITEM_SPRINT_CHANGED: 'The work item goes back to where it was planned before.',
  SPRINT_CREATED: 'The sprint becomes cancelled. It is not deleted.',
  SPRINT_UPDATED: 'The earlier details of the sprint come back.',
  SPRINT_STARTED: 'The sprint is planned again and no longer running.',
  SPRINT_COMPLETED: 'The sprint is open again, and the unfinished items that left it come back.',
  SPRINT_CANCELLED: 'The sprint is open again, and the unfinished items that left it come back.',
  WORKSPACE_CREATED: 'The workspace becomes inactive. It is not deleted.',
  WORKSPACE_UPDATED: 'The earlier details of the workspace come back.',
  WORKSPACE_STATUS_CHANGED: 'The workspace gets its earlier state back, and its departments and projects follow.',
  DEPARTMENT_CREATED: 'The department becomes inactive. It is not deleted.',
  DEPARTMENT_UPDATED: 'The earlier settings of the department come back.',
  DEPARTMENT_STATUS_CHANGED: 'The department gets its earlier state back, and its projects follow.',
  DEPARTMENT_HEAD_CHANGED: 'The department gets its earlier head back, or none if it had none.',
  EMPLOYEE_SUSPENDED: 'The employee can sign in and work again.',
  EMPLOYEE_ACTIVATED: 'The employee is suspended again.',
  EMPLOYEE_ROLE_CHANGED: 'The employee gets the earlier role back.',
}

export const effectOf = (entry: Entry) => EFFECT[entry.action ?? ''] ?? 'The state before this action comes back.'

/** As in the backend's RollbackService. */
export const NOT_POSSIBLE: [string, string][] = [
  ['Approving an application, or adding the first Admin', 'The account exists and its password was handed over. Suspend or terminate the employee instead.'],
  ['Rejecting an application', 'The decision is final for the applicant, who can register again.'],
  ['Terminating an employee', 'A terminated account can never be used again. That rule protects against a mistake or misuse.'],
  ['Resetting a password', 'The old password is not stored anywhere. Reset it again instead.'],
  ['Comments', 'Their text is never copied into the audit log, so there is nothing to bring back.'],
  ['Reopening a sprint', 'Complete or cancel the sprint again instead.'],
]

const LOOPBACK = ['127.0.0.1', '::1', '0:0:0:0:0:0:0:1']

/** Somebody who works on the computer that runs the backend has the same address as everyone else who does. */
export function addressText(ip: string | undefined): string {
  if (!ip) return 'IP address not available'
  if (!LOOPBACK.includes(ip)) return `IP ${ip}`
  return `IP ${ip === LOOPBACK[2] ? '::1' : ip} (the computer that runs WorkTrack)`
}
