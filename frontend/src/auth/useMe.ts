import { useSyncExternalStore } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api, data } from '../api/client'
import type { components } from '../api/schema'
import { session } from './session'

export type Me = components['schemas']['MyProfileDTO']

export function useToken() {
  return useSyncExternalStore(session.subscribe, session.token)
}

export function useMe() {
  const token = useToken()
  return useQuery({ queryKey: ['me'], queryFn: () => data(api.GET('/me')), enabled: token !== null, staleTime: 5 * 60_000 })
}

export function displayName(me: Me): string {
  return [me.firstName, me.lastName].filter(Boolean).join(' ') || me.empId || 'Your account'
}
