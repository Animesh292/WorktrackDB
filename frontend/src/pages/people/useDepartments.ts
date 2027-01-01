import { useQuery } from '@tanstack/react-query'
import { api, data } from '../../api/client'
import { personName } from '../../work/names'
import { useMe } from '../../auth/useMe'

export type Place = { workspaceId: number; workspaceName: string; deptId: string; deptName: string; head?: string; headName?: string }

/** The departments the person looks after: their own, or every department for a Super-Admin. */
export function useDepartments() {
  const me = useMe().data
  const everywhere = me?.role === 'Super-Admin'
  const all = useQuery({
    queryKey: ['dashboard', 'organisation', 'places'],
    queryFn: async () => {
      const places: Place[] = []
      for (let page = 0; page < 20; page++) {
        const result = await data(api.GET('/dashboards/super-admin/departments', { params: { query: { page, size: 100 } } }))
        places.push(...(result.content ?? []).map((d) => ({ workspaceId: d.workspaceId!, workspaceName: d.workspaceName ?? '', deptId: d.deptId!, deptName: d.deptName ?? '', head: d.departmentHeadEmpId, headName: personName({ empId: d.departmentHeadEmpId, firstName: d.departmentHeadFirstName, lastName: d.departmentHeadLastName }) })))
        if (result.last !== false) break
      }
      return places
    },
    enabled: everywhere,
  })
  const own: Place[] = me?.departments?.map((d) => ({ workspaceId: d.workspaceId!, workspaceName: d.workspaceName ?? '', deptId: d.deptId!, deptName: d.deptName ?? '' })) ?? []
  return { places: everywhere ? all.data ?? [] : own, error: all.error, everywhere }
}

export const placeKey = (p: { workspaceId?: number; deptId?: string }) => `${p.workspaceId}:${p.deptId}`
