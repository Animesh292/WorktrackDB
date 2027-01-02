import { expect, test } from 'vitest'
import { endOf } from './dates'

test('the end includes the first day and stays in a shorter month', () => {
  expect(endOf('2027-01-04', { days: 14 })).toBe('2027-01-17')
  expect(endOf('2027-01-04', { months: 1 })).toBe('2027-02-03')
  expect(endOf('2027-01-31', { months: 1 })).toBe('2027-02-28')
  expect(endOf('2027-11-01', { months: 3 })).toBe('2028-01-31')
})
