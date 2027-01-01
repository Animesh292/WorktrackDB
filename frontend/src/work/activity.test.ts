import { expect, it } from 'vitest'
import { changesIn, notificationTitle, summary } from './activity'
import { timeAgo } from './time'

it('shows a status change in words', () => {
  const entry = { action: 'ITEM_STATUS_CHANGED', description: 'EM000002 moved APP-1 from IN_PROGRESS to IN_REVIEW', oldValue: 'IN_PROGRESS', newValue: 'IN_REVIEW' }
  expect(summary(entry)).toBe('EM000002 moved APP-1')
  expect(changesIn(entry)).toEqual([{ field: 'Status', from: 'In progress', to: 'In review' }])
})

it('leaves the internal number of a sprint to the link', () => {
  expect(summary({ action: 'ITEM_SPRINT_CHANGED', description: 'EM000002 moved APP-1 to sprint 17' })).toBe('EM000002 moved APP-1')
  expect(summary({ action: 'ITEM_SPRINT_CHANGED', description: 'EM000002 moved APP-1 to the backlog' })).toBe('EM000002 moved APP-1 to the backlog')
})

it.each([['APP-1 is now IN_REVIEW', 'APP-1 is now in review'], ['You were added to Shop as CONTRIBUTOR', 'You were added to Shop as contributor'], ['New comment on APP-1', 'New comment on APP-1'], ['Sprint Sprint 1 was started', 'Sprint 1 was started'], ['Sprint Easter was started', 'Sprint Easter was started']])(
  '%s', (title, text) => expect(notificationTitle(title)).toBe(text))

it('shows edited fields, emptied ones too', () => {
  expect(changesIn({ action: 'ITEM_UPDATED', oldValue: '{"title":"A","dueDate":"2027-01-01"}', newValue: '{"title":"B","dueDate":null}' })).toEqual([
    { field: 'Title', from: 'A', to: 'B' }, { field: 'Due date', from: '2027-01-01', to: 'nothing' },
  ])
})

it.each(['not json', '[1]', 'null', undefined])('survives values that are not an object: %s', (value) => expect(changesIn({ action: 'ITEM_UPDATED', oldValue: value, newValue: value })).toEqual([]))

it('reads times without a zone as UTC', () => {
  const now = new Date('2027-01-01T12:00:00Z')
  expect(timeAgo('2027-01-01T11:59:40.123', now)).toBe('Just now')
  expect(timeAgo('2027-01-01T11:15:00', now)).toBe('45 min ago')
  expect(timeAgo('2027-01-01T09:30:00', now)).toBe('2 h ago')
})
