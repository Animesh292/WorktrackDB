import { expect, it } from 'vitest'
import { headline, movement, workLine } from './status'

it.each([
  [3, 1, 2, '1 item blocked, 2 overdue'],
  [3, 2, 0, '2 items are blocked'],
  [3, 0, 1, '1 item is overdue'],
  [1, 0, 0, 'On track, with 1 item moving'],
  [0, 0, 0, 'Nothing is moving right now'],
])('moving %i, blocked %i, overdue %i', (moving, blocked, overdue, text) => expect(headline(blocked, overdue, movement(moving))).toBe(text))

it('puts blocked work beside the line and leaves cancelled work out', () => {
  const line = workLine({ BACKLOG: 4, BLOCKED: 2, CANCELLED: 9 })
  expect(line.stations.map((s) => s.count)).toEqual([4, 0, 0, 0, 0])
  expect(line.siding).toMatchObject({ count: 2, after: 2 })
})
