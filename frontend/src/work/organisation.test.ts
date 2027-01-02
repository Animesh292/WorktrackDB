import { expect, it, test } from 'vitest'
import { codeFrom, gapOf, missingIn, placeOf } from './organisation'

test.each([
  ['Quality', [], 'QUAL'], ['Quality', ['QUAL'], 'QUAL2'], ['Human resources', ['HR', 'HR2'], 'HR3'],
  ['One two three four five', ['OTTFF'], 'OTTF2'], ['', [], ''],
])('%s with %j taken gives %s', (name, taken, code) => expect(codeFrom(name, taken)).toBe(code))

const ready = { status: 'Active', workspaceStatus: 'Active', departmentHeadEmpId: 'EM000002', headEligible: true, employees: 1, capacity: 2 }

it('names what keeps people from being approved', () => {
  expect(gapOf(ready)).toBeNull()
  expect(gapOf({ ...ready, departmentHeadEmpId: undefined })?.label).toBe('No head')
  expect(gapOf({ ...ready, headEligible: false })?.label).toBe('Head not available')
  expect(gapOf({ ...ready, employees: 2 })?.label).toBe('Full')
  expect(gapOf({ ...ready, headEligible: false, workspaceStatus: 'Inactive' })).toBeNull()
})

it('asks for a department first and for an Admin next', () => {
  expect(missingIn({ status: 'Active', activeAdmins: 0 }, [])).toEqual(['department', 'admin'])
  expect(missingIn({ status: 'Active', activeAdmins: 0 }, [{ status: 'Inactive' }])).toEqual(['department', 'admin'])
  expect(missingIn({ status: 'Active', activeAdmins: 0 }, [ready])).toEqual(['admin'])
  expect(missingIn({ status: 'Active', activeAdmins: 1 }, [ready])).toEqual([])
  expect(missingIn({ status: 'Inactive', activeAdmins: 0 }, [])).toEqual([])
})

it('leaves out the parts of an address that are not known', () => expect(placeOf({ city: 'Pune', country: 'India' })).toBe('Pune, India'))
