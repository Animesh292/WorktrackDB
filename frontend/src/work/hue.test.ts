import { expect, test } from 'vitest'
import { hueOf } from './hue'

test('a name keeps its colour, and names spread over the eight colours', () => {
  expect(hueOf('Kiran Shah')).toBe(hueOf('Kiran Shah'))
  const names = ['Asha Rao', 'Kiran Shah', 'Ravi Iyer', 'Noor Khan', 'Mira Bose', 'Leo Paul', 'Priya Hegde', 'Harsh Vora', 'Dev Menon', 'Isha Jain']
  for (const name of names) expect(hueOf(name)).toMatch(/^hue-[0-7]$/)
  expect(new Set(names.map(hueOf)).size).toBeGreaterThan(3)
})
