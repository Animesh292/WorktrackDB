import { useMemo } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api, data } from '../api/client'

export type Person = { empId?: string; firstName?: string; lastName?: string }

/** The name, or the employee id for an account without one, such as the first Super-Admin. */
export function personName(person: Person): string {
  return [person.firstName, person.lastName].map((part) => part?.trim()).filter(Boolean).join(' ') || person.empId || ''
}

/** For a list to choose from: the id tells two people with the same name apart. */
export function nameAndId(person: Person): string {
  const name = personName(person)
  return name === person.empId ? name : `${name} (${person.empId})`
}

export type Names = {
  /** The name for an employee id. Two people with the same name are shown with their ids, and somebody unknown by the id alone. */
  of: (empId: string | undefined) => string
  withId: (empId: string | undefined) => string
  /** Replaces the employee ids in a sentence of the backend. The result is text, never markup. */
  inText: (text: string) => string
}

export function namesFrom(people: Person[]): Names {
  const known = new Map(people.map((p) => [p.empId ?? '', p]))
  const count = new Map<string, number>()
  for (const p of people) count.set(personName(p), (count.get(personName(p)) ?? 0) + 1)
  const withId = (empId = '') => nameAndId(known.get(empId) ?? { empId })
  const of = (empId = '') => {
    const name = personName(known.get(empId) ?? { empId })
    return (count.get(name) ?? 0) > 1 ? withId(empId) : name
  }
  return { of, withId, inText: (text) => text.replace(/\bEM\d+\b/g, (empId) => of(empId)) }
}

/** The names of everyone who appears in a project. Until they are loaded, and when they cannot be, the ids are shown. */
export function useNames(projectId: number | undefined): Names {
  const people = useQuery({
    queryKey: ['project', projectId, 'people'],
    queryFn: () => data(api.GET('/projects/{projectId}/members/people', { params: { path: { projectId: projectId! } } })),
    enabled: Boolean(projectId) && projectId! > 0,
  }).data
  return useMemo(() => namesFrom(people ?? []), [people])
}
