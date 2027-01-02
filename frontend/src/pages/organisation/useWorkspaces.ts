import { useQuery } from '@tanstack/react-query'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'

export type Workspace = components['schemas']['WorkspaceOverviewDTO']

/** Every workspace, also inactive and empty ones. Only for a Super-Admin. */
export function useWorkspaces(enabled = true) {
  return useQuery({ queryKey: ['dashboard', 'workspaces'], queryFn: () => data(api.GET('/admin/workspaces')), enabled })
}
