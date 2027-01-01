import { expect, it } from 'vitest'
import { insideLink } from './Notifications'

it.each([['/projects/1/work-items/2', true], ['//evil.example', false], ['/\\evil.example', false], ['https://evil.example', false], ['javascript:alert(1)', false], [undefined, false]])(
  '%s', (link, inside) => expect(insideLink(link)).toBe(inside ? link : null))
