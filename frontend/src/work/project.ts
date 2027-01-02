import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useOutletContext } from 'react-router'
import { api, data } from '../api/client'
import type { components } from '../api/schema'

export type Project = components['schemas']['ProjectResponseDTO']
export type ProjectStatus = components['schemas']['ProjectStatus']
export type ProjectRole = components['schemas']['ProjectRole']
export type Permissions = components['schemas']['MyProjectPermissionsDTO']
export type Permission = components['schemas']['ProjectPermission']

export const PROJECT_STATUS: Record<ProjectStatus, { label: string; tone: string }> = {
  DRAFT: { label: 'Draft', tone: 'backlog' },
  ACTIVE: { label: 'Active', tone: 'in_progress' },
  COMPLETED: { label: 'Completed', tone: 'completed' },
  CANCELLED: { label: 'Cancelled', tone: 'cancelled' },
  RETIRED: { label: 'Retired', tone: 'retired' },
}

/** Why nothing in the project can be changed. Empty while it can. */
export function readOnlyReason(project: Project, permissions: Permissions): string {
  if (!permissions.readOnly) return ''
  if (project.status === 'RETIRED') return 'This project is retired and can only be read until it is restored.'
  if (project.status === 'COMPLETED' || project.status === 'CANCELLED') return 'This project is closed and can only be read.'
  return 'The department or its workspace is inactive, so this project rests and can only be read.'
}

export const ROLE_LABEL: Record<ProjectRole, string> = { OWNER: 'Owner', MANAGER: 'Manager', CONTRIBUTOR: 'Contributor', VIEWER: 'Viewer' }
export const ROLES = Object.keys(ROLE_LABEL) as ProjectRole[]

export type ProjectContext = { project: Project; projectId: number; can: (permission: Permission) => boolean; permissions: Permissions }
export const useProject = () => useOutletContext<ProjectContext>()

export function useProjectQueries(projectId: number) {
  const params = { path: { projectId } }
  const enabled = Number.isInteger(projectId) && projectId > 0
  return {
    project: useQuery({ queryKey: ['project', projectId], queryFn: () => data(api.GET('/projects/{projectId}', { params })), enabled }),
    permissions: useQuery({ queryKey: ['project', projectId, 'permissions'], queryFn: () => data(api.GET('/projects/{projectId}/members/me/permissions', { params })), enabled }),
    metrics: useQuery({ queryKey: ['project', projectId, 'metrics'], queryFn: () => data(api.GET('/projects/{projectId}/metrics', { params })), enabled }),
  }
}

/** A change. It loads again everything that the change can touch, also when it was refused because the state is no longer the one on the screen. */
export function useChange<T, R>(change: (input: T) => Promise<R>, done?: (result: R) => void) {
  const queries = useQueryClient()
  return useMutation({
    mutationFn: change,
    onSuccess: done,
    onSettled: () => {
      for (const key of ['project', 'projects', 'dashboard', 'work', 'audit', 'registrations']) void queries.invalidateQueries({ queryKey: [key] })
    },
  })
}
