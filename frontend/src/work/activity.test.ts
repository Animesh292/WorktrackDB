import { expect, it } from 'vitest'
import { changesIn, notificationTitle, summary } from './activity'
import { addressText } from './rollback'
import { istTime, startOfIstDay, timeAgo, timeLeft } from './time'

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

it('names edited fields in words, also the head of a department', () => {
  expect(summary({ action: 'PROJECT_UPDATED', description: 'EM000002 changed name, targetEndDate of the project' })).toBe('EM000002 changed name, target end date of the project')
  expect(changesIn({ action: 'DEPARTMENT_HEAD_CHANGED', oldValue: undefined, newValue: 'EM000002' })).toEqual([{ field: 'Head', from: 'nobody', to: 'EM000002' }])
})

it('uses Indian time, across midnight and noon', () => {
  expect(istTime('2027-01-01T20:37:35.9')).toBe('2 Jan 2027, 2:07:35 am IST')
  expect(istTime('2027-01-01T06:30:00')).toBe('1 Jan 2027, 12:00:00 pm IST')
  expect(istTime('2027-01-01T18:30:00')).toBe('2 Jan 2027, 12:00:00 am IST')
  expect(startOfIstDay('2027-01-02')).toBe('2027-01-01T18:30:00')
  expect(startOfIstDay('2026-12-31', 1)).toBe('2026-12-31T18:30:00')
})

it('never promises more time than is left', () => {
  const now = new Date('2027-01-01T12:00:00Z')
  expect(timeLeft('2027-01-02T11:59:59', now)).toBe('23 h 59 min 59 s')
  expect(timeLeft('2027-01-01T12:05:30', now)).toBe('5 min 30 s')
  expect(timeLeft('2027-01-01T13:02:03', now)).toBe('1 h 02 min 03 s')
  expect(timeLeft('2027-01-01T11:00:00', now)).toBe('0 s')
})

it('explains the address of the own computer', () => {
  expect(addressText('203.0.113.7')).toBe('IP 203.0.113.7')
  expect(addressText('0:0:0:0:0:0:0:1')).toBe('IP ::1 (the computer that runs WorkTrack)')
  expect(addressText(undefined)).toBe('IP address not available')
})

it.each(['not json', '[1]', 'null', undefined])('survives values that are not an object: %s', (value) => expect(changesIn({ action: 'ITEM_UPDATED', oldValue: value, newValue: value })).toEqual([]))

it('reads times without a zone as UTC', () => {
  const now = new Date('2027-01-01T12:00:00Z')
  expect(timeAgo('2027-01-01T11:59:40.123', now)).toBe('Just now')
  expect(timeAgo('2027-01-01T11:15:00', now)).toBe('45 min ago')
  expect(timeAgo('2027-01-01T09:30:00', now)).toBe('2 h ago')
})
