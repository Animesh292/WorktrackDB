import { expect, test } from 'vitest'
import { keyFrom } from './key'

test.each([
  ['Website relaunch', 'WR'], ['Payroll', 'PAYR'], ['The future of the office', 'FO'], ['App', 'APP'], ['Café über 2', 'CU2'],
  ['one two three four five six', 'OTTFF'], ['the', 'THE'], ['परियोजना', 'PRJ'], ['  ', ''], ['', ''],
])('%s gives %s', (name, key) => expect(keyFrom(name)).toBe(key))
