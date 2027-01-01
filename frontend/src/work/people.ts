import type { components } from '../api/schema'

export type SystemRole = components['schemas']['SystemRole']
export type Employee = components['schemas']['EmployeeProgressDTO']
export type Action = 'suspend' | 'activate' | 'terminate' | 'role' | 'password'

export const SYSTEM_ROLES: SystemRole[] = ['Staff', 'Admin', 'Super-Admin']

/** What to offer for an employee, as in the backend's EmployeeLifecyclePolicies. Who is a Permanent Super-Admin is not in the API, so the backend can still refuse. */
export function actionsFor(actor: { empId?: string; role?: SystemRole }, target: Employee): Action[] {
  if (!actor.role || actor.role === 'Staff' || actor.empId === target.empId) return []
  if (actor.role === 'Admin' && target.role !== 'Staff') return []
  const change: Action[] = target.employeeStatus === 'Terminated' ? [] : ['role', 'password']
  if (target.employeeStatus === 'Active') return [...change, 'suspend', 'terminate']
  if (target.employeeStatus === 'Suspended') return ['activate', ...change, 'terminate']
  return change
}

/** The roles an actor can give. An Admin only promotes Staff to Admin, and approves only Staff. */
export function rolesToGive(actor: SystemRole | undefined, current?: SystemRole): SystemRole[] {
  if (actor === 'Super-Admin') return SYSTEM_ROLES.filter((role) => role !== current)
  return current ? ['Admin'] : ['Staff']
}
