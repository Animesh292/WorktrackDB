import { expect, test } from 'vitest'
import type { Item } from './item'
import { loadOf, shareOut } from './share'

const card = (id: number, estimationPoints?: number, assigneeEmpId?: string): Item => ({ id, estimationPoints, assigneeEmpId })

test('cards go to who has the least to do, and assigned cards stay', () => {
  const items = [card(1, 5, 'A'), card(2, 3), card(3, 1), card(4)]
  expect(shareOut(items, {}, ['A', 'B'])).toEqual({ 2: 'B', 3: 'B', 4: 'B' })
  expect(shareOut([card(1), card(2), card(3)], {}, ['A', 'B'])).toEqual({ 1: 'A', 2: 'B', 3: 'A' })
})

test('a choice that is not saved yet counts, also nobody', () => {
  expect(shareOut([card(1, 2, 'A'), card(2, 2)], { 1: '' }, ['A', 'B'])).toEqual({ 1: 'A', 2: 'B' })
  expect(shareOut([card(1)], {}, [])).toEqual({})
})

test('the load of each person', () => {
  expect(loadOf([card(1, 5, 'A'), card(2), card(3, 1, 'A')])).toEqual([{ empId: 'A', cards: 2, points: 6 }, { empId: '', cards: 1, points: 0 }])
})
