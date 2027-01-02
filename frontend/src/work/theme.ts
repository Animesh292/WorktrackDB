import { useSyncExternalStore } from 'react'

export type Theme = 'system' | 'light' | 'dark'
const KEY = 'worktrack.theme'
const THEMES: Theme[] = ['system', 'light', 'dark']
const listeners = new Set<() => void>()

const read = (): Theme => THEMES.find((t) => t === localStorage.getItem(KEY)) ?? 'system'

/** Puts the choice on the page. Called before the first picture, so that nothing flashes. */
export function applyTheme(theme: Theme = read()) {
  if (theme === 'system') delete document.documentElement.dataset.theme
  else document.documentElement.dataset.theme = theme
}

export const nextTheme = (theme: Theme): Theme => THEMES[(THEMES.indexOf(theme) + 1) % THEMES.length]!

/** Light, dark, or as the device is set. Kept in this browser. */
export function useTheme(): [Theme, (theme: Theme) => void] {
  const theme = useSyncExternalStore((listener) => { listeners.add(listener); return () => listeners.delete(listener) }, read)
  return [theme, (next) => { localStorage.setItem(KEY, next); applyTheme(next); listeners.forEach((l) => l()) }]
}
