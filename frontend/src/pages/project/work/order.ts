export type Neighbour = { afterItemId: number } | { beforeItemId: number }

/** The place for a card that is dropped at this height: before the first card whose middle is lower. */
export function dropIndex(middles: number[], y: number): number {
  const index = middles.findIndex((middle) => y < middle)
  return index < 0 ? middles.length : index
}

/** `index` counts without the moved card itself. */
export function orderAfter(ids: number[], moved: number, index: number): number[] {
  const rest = ids.filter((id) => id !== moved)
  return [...rest.slice(0, index), moved, ...rest.slice(index)]
}

/** What the API needs to know: the card above, or for the first place the card below. Null in an empty lane. */
export function neighbourFor(ids: number[], moved: number, index: number): Neighbour | null {
  const rest = ids.filter((id) => id !== moved)
  if (index > 0 && rest.length) return { afterItemId: rest[Math.min(index, rest.length) - 1]! }
  return rest.length ? { beforeItemId: rest[0]! } : null
}
