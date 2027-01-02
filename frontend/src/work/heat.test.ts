import { expect, test } from 'vitest'
import { heatOf, progressOf, timeGone } from './heat'
import type { Item } from './item'

const TODAY = '2027-01-10'
const item = (values: Partial<Item>): Item => ({ status: 'BACKLOG', priority: 'MEDIUM', createdAt: '2027-01-01T10:00:00', ...values })
const heat = (values: Partial<Item>) => heatOf(item(values), TODAY).heat

test('without a deadline only the priority counts', () => {
  expect(['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((priority) => heat({ priority: priority as Item['priority'] }))).toEqual(['calm', 'calm', 'warm', 'hot'])
})

test('the same priority gets hotter as the deadline comes closer', () => {
  expect(['2027-03-30', '2027-01-24', '2027-01-12', '2027-01-09'].map((dueDate) => heat({ dueDate }))).toEqual(['calm', 'warm', 'hot', 'burning'])
})

test('progress cools a card down', () => {
  const dueDate = '2027-01-12'
  expect(heat({ dueDate, status: 'IN_PROGRESS' })).toBe('hot')
  expect(heat({ dueDate, status: 'IN_REVIEW' })).toBe('warm')
  expect(heat({ dueDate: '2026-12-01', status: 'COMPLETED', priority: 'CRITICAL' })).toBe('done')
})

test('finished parts are the progress until the item is in review', () => {
  expect(progressOf(item({ status: 'IN_PROGRESS', partsTotal: 4, partsDone: 1 }))).toBe(0.25)
  expect(progressOf(item({ status: 'IN_PROGRESS', partsTotal: 0, partsDone: 0 }))).toBe(0.5)
  expect(progressOf(item({ status: 'IN_REVIEW', partsTotal: 4, partsDone: 1 }))).toBe(0.85)
})

test('time runs from the start date, or else from the creation', () => {
  expect(timeGone(item({ dueDate: '2027-01-18' }), TODAY)).toBe(0.5)
  expect(timeGone(item({ startDate: '2027-01-10', dueDate: '2027-01-18' }), TODAY)).toBe(0)
  expect(timeGone(item({ dueDate: '2026-12-01' }), TODAY)).toBe(1)
  expect(timeGone(item({}), TODAY)).toBeNull()
})

test('the words name the deadline', () => {
  const text = (dueDate: string, status: Item['status'] = 'IN_PROGRESS') => heatOf(item({ dueDate, status }), TODAY).text
  expect(text('2027-01-09')).toBe('1 day overdue')
  expect(text('2027-01-10')).toBe('Due today, behind')
  expect(text('2027-01-11', 'IN_REVIEW')).toBe('Due tomorrow')
  expect(text('2027-01-20')).toBe('10 days left')
  expect(text('2027-01-20', 'BACKLOG')).toBe('10 days left, behind')
})
