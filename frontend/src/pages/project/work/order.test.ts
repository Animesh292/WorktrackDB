import { expect, test } from 'vitest'
import { dropIndex, neighbourFor, orderAfter } from './order'

test('a card lands before the first card whose middle is lower than the pointer', () => {
  expect([0, 15, 25, 99].map((y) => dropIndex([10, 20, 30], y))).toEqual([0, 1, 2, 3])
  expect(dropIndex([], 5)).toBe(0)
})

test('the neighbour is the card above, or the one below for the first place', () => {
  expect(neighbourFor([1, 2, 3], 3, 0)).toEqual({ beforeItemId: 1 })
  expect(neighbourFor([1, 2, 3], 1, 1)).toEqual({ afterItemId: 2 })
  expect(neighbourFor([1, 2, 3], 9, 3)).toEqual({ afterItemId: 3 })
  expect(neighbourFor([], 9, 0)).toBeNull()
  expect(neighbourFor([9], 9, 0)).toBeNull()
})

test('the order after a move', () => {
  expect(orderAfter([1, 2, 3], 1, 2)).toEqual([2, 3, 1])
  expect(orderAfter([1, 2], 9, 1)).toEqual([1, 9, 2])
})
