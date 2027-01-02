/** The same person or project always gets the same of the eight calm colours. */
export function hueOf(text: string): string {
  let sum = 7
  for (const letter of text) sum = (sum * 31 + letter.codePointAt(0)!) % 100_003
  return `hue-${sum % 8}`
}
