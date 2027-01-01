import { expect, it } from 'vitest'
import { actionsFor, rolesToGive, type Employee } from './people'

const person = (role: Employee['role'], employeeStatus: Employee['employeeStatus'] = 'Active'): Employee => ({ empId: 'X', role, employeeStatus })

it('lets an Admin manage Staff only', () => {
  const admin = { empId: 'A', role: 'Admin' as const }
  expect(actionsFor(admin, person('Staff'))).toEqual(['role', 'password', 'suspend', 'terminate'])
  expect(actionsFor(admin, person('Staff', 'Suspended'))).toEqual(['activate', 'role', 'password', 'terminate'])
  expect(actionsFor(admin, person('Admin'))).toEqual([])
  expect(rolesToGive('Admin', 'Staff')).toEqual(['Admin'])
  expect(rolesToGive('Admin')).toEqual(['Staff'])
})

it('offers nothing to Staff, on oneself or for a terminated account', () => {
  expect(actionsFor({ empId: 'S', role: 'Staff' }, person('Staff'))).toEqual([])
  expect(actionsFor({ empId: 'X', role: 'Super-Admin' }, person('Super-Admin'))).toEqual([])
  expect(actionsFor({ empId: 'A', role: 'Super-Admin' }, person('Staff', 'Terminated'))).toEqual([])
})
