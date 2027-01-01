import { expect, it } from 'vitest'
import { nameAndId, namesFrom, personName } from './names'

const names = namesFrom([
  { empId: 'EM000001' }, { empId: 'EM000002', firstName: 'Kiran', lastName: 'Shah' }, { empId: 'EM000003', firstName: 'Ravi', lastName: 'Iyer' },
  { empId: 'EM000004', firstName: 'Ravi', lastName: 'Iyer' }, { empId: 'EM000005', firstName: '$& EM000002', lastName: ' ' },
])

it('shows a name, or the id when there is none', () => {
  expect(names.of('EM000002')).toBe('Kiran Shah')
  expect(names.withId('EM000002')).toBe('Kiran Shah (EM000002)')
  expect(['EM000001', 'EM999999', undefined].map(names.of)).toEqual(['EM000001', 'EM999999', ''])
  expect(names.withId('EM000001')).toBe('EM000001')
})

it('tells two people with the same name apart', () => expect([names.of('EM000003'), names.of('EM000004')]).toEqual(['Ravi Iyer (EM000003)', 'Ravi Iyer (EM000004)']))

it('replaces ids in a sentence once, whatever the name contains', () => {
  expect(names.inText('EM000002 assigned APP-1 to EM000001')).toBe('Kiran Shah assigned APP-1 to EM000001')
  expect(names.inText('EM000005 created APP-2')).toBe('$& EM000002 created APP-2')
})

it('copes with half a name', () => {
  expect(personName({ empId: 'EM000006', firstName: 'Noor', lastName: undefined })).toBe('Noor')
  expect(nameAndId({ empId: 'EM000006', firstName: '', lastName: '' })).toBe('EM000006')
})
