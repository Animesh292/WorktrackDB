import { expect, test } from 'vitest'
import { percent, reason } from './health'

const now = new Date(2027, 0, 11, 23, 30)

test('the reason starts with what is worst', () => {
  expect(reason({ health: 'LATE', targetEndDate: '2027-01-08', blockedItems: 2, overdueItems: 1 }, now)).toBe('3 days late, 2 blocked, 1 overdue')
  expect(reason({ health: 'LATE', targetEndDate: '2027-01-10' }, now)).toBe('1 day late')
  expect(reason({ health: 'BEHIND', startDate: '2027-01-01', targetEndDate: '2027-01-21' }, now)).toBe('50% of the time gone')
  expect(reason({ health: 'AT_RISK', blockedItems: 0, overdueItems: 4 }, now)).toBe('4 overdue')
  expect(reason({ health: 'ON_TRACK' }, now)).toBe('')
  expect(reason({ status: 'COMPLETED', overdueItems: 4 }, now)).toBe('') // nobody can change them any more
})

test('a project without work has no progress', () => {
  expect(percent(0, 0)).toBe(0)
  expect(percent(1, 3)).toBe(33)
})
