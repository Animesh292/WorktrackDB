import { useQuery } from '@tanstack/react-query'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'
import { personName } from '../../work/names'
import { useMe } from '../../auth/useMe'

export type Place = { workspaceId: number; workspaceName: string; deptId: string; deptName: string; head?: string; headName?: string }

export type Department = components['schemas']['DepartmentOverviewDTO']

const asPlace = (d: Department): Place => ({ workspaceId: d.workspaceId!, workspaceName: d.workspaceName ?? '', deptId: d.deptId!, deptName: d.deptName ?? d.deptId ?? '', head: d.departmentHeadEmpId, headName: headOf(d) })

export const headOf = (d: Department) => personName({ empId: d.departmentHeadEmpId, firstName: d.departmentHeadFirstName, lastName: d.departmentHeadLastName })

/** Every department with its settings and figures. Only for a Super-Admin. */
export function useAllDepartments(enabled = true) {
  return useQuery({
    queryKey: ['dashboard', 'organisation', 'places'],
    queryFn: async () => {
      const departments: Department[] = []
      for (let page = 0; page < 20; page++) {
        const result = await data(api.GET('/dashboards/super-admin/departments', { params: { query: { page, size: 100 } } }))
        departments.push(...(result.content ?? []))
        if (result.last !== false) break
      }
      return departments
    },
    enabled,
  })
}

/** The departments the person looks after: their own, or every department for a Super-Admin. */
export function useDepartments() {
  const me = useMe().data
  const everywhere = me?.role === 'Super-Admin'
  const all = useAllDepartments(everywhere)
  const own: Place[] = me?.departments?.map((d) => ({ workspaceId: d.workspaceId!, workspaceName: d.workspaceName ?? '', deptId: d.deptId!, deptName: d.deptName ?? '' })) ?? []
  return { places: everywhere ? all.data?.map(asPlace) ?? [] : own, error: all.error, everywhere }
}

export const placeKey = (p: { workspaceId?: number; deptId?: string }) => `${p.workspaceId}:${p.deptId}`
