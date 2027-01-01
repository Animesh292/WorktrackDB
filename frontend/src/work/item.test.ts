import { expect, it } from 'vitest'
import { changesOf, EMPTY_ITEM } from './item'
import { nextSteps } from './steps'
import type { Permission } from './project'
import type { WorkStatus } from './status'

const CONTRIBUTOR: Permission[] = ['VIEW_PROJECT', 'CREATE_WORK_ITEMS', 'UPDATE_OWN_WORK_ITEMS', 'CHANGE_WORK_ITEM_STATUS']
const MANAGER: Permission[] = [...CONTRIBUTOR, 'UPDATE_ANY_WORK_ITEMS', 'REVIEW_WORK']
const steps = (status: WorkStatus, granted: Permission[], assigneeEmpId: string | undefined) => nextSteps({ status, assigneeEmpId }, (p) => granted.includes(p), 'ME')

it('takes an assignee as far as the review', () => {
  expect(steps('IN_PROGRESS', CONTRIBUTOR, 'ME')).toEqual(['IN_REVIEW', 'BLOCKED', 'BACKLOG'])
  expect(steps('IN_REVIEW', CONTRIBUTOR, 'ME')).toEqual(['IN_PROGRESS', 'BLOCKED'])
  expect(steps('COMPLETED', CONTRIBUTOR, 'ME')).toEqual([])
  expect(steps('CANCELLED', CONTRIBUTOR, 'ME')).toEqual([])
})

it('offers a contributor nothing on the work of others', () => {
  expect(steps('IN_PROGRESS', CONTRIBUTOR, 'OTHER')).toEqual([])
  expect(steps('IN_PROGRESS', CONTRIBUTOR, undefined)).toEqual([])
})

it('lets a manager finish and reopen the work of others', () => {
  expect(steps('IN_REVIEW', MANAGER, 'OTHER')).toEqual(['COMPLETED', 'IN_PROGRESS', 'BLOCKED', 'CANCELLED'])
  expect(steps('CANCELLED', MANAGER, undefined)).toEqual(['BACKLOG'])
})

it('sends only changed fields and names the emptied ones', () => {
  const before = { ...EMPTY_ITEM, title: 'A', dueDate: '2027-01-02', parentId: '4', estimationPoints: '3' }
  expect(changesOf(before, before)).toEqual({})
  expect(changesOf(before, { ...before, title: 'B', estimationPoints: '0', dueDate: '', parentId: '' })).toEqual({ title: 'B', estimationPoints: 0, clear: ['parentId', 'dueDate'] })
})
