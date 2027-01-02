const SMALL = new Set(['a', 'an', 'and', 'for', 'in', 'of', 'on', 'our', 'the', 'to', 'with'])

/** A short key from a project name: the first letters of several words, or the start of a single one. Empty while there is no usable letter. */
export function keyFrom(name: string): string {
  const words = name.normalize('NFD').replace(/\p{M}/gu, '').toUpperCase().match(/[A-Z0-9]+/g) ?? []
  const main = words.filter((word) => !SMALL.has(word.toLowerCase()))
  const used = main.length ? main : words
  const key = used.length > 1 ? used.map((word) => word[0]).join('').slice(0, 5) : (used[0] ?? '').slice(0, 4)
  // A name in another script has no letter that a key may contain
  return key || (name.trim() ? 'PRJ' : '')
}
