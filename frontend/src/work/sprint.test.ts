import { expect, it } from 'vitest'
import { localToday, timeLeft } from './sprint'

it.each([['2027-03-10', '5 days left'], ['2027-03-14', '1 day left'], ['2027-03-15', 'Last day'], ['2027-03-16', 'Ended yesterday'], ['2027-04-01', 'Ended 17 days ago']])(
  'on %s: %s', (today, text) => expect(timeLeft({ state: 'ACTIVE', endDate: '2027-03-15' }, today)).toBe(text))

it('says nothing about a sprint that is not running', () => expect(timeLeft({ state: 'PLANNED', endDate: '2027-03-15' }, '2027-03-10')).toBeNull())

it('uses the local date', () => expect(localToday(new Date(2027, 0, 5, 0, 30))).toBe('2027-01-05'))
