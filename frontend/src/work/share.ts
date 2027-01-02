import type { Item } from './item'

const weight = (item: Item) => item.estimationPoints || 1

/** Gives each card without an assignee to the person who has the least to do. The largest cards first, so that it comes out even. */
export function shareOut(items: Item[], assigned: Record<number, string>, people: string[]): Record<number, string> {
  if (people.length === 0) return assigned
  const load = new Map(people.map((empId) => [empId, 0]))
  const who = (item: Item) => assigned[item.id!] ?? item.assigneeEmpId ?? ''
  for (const item of items) if (load.has(who(item))) load.set(who(item), load.get(who(item))! + weight(item))
  const result = { ...assigned }
  for (const item of items.filter((i) => !who(i)).sort((a, b) => weight(b) - weight(a))) {
    const next = people.reduce((least, empId) => (load.get(empId)! < load.get(least)! ? empId : least))
    result[item.id!] = next
    load.set(next, load.get(next)! + weight(item))
  }
  return result
}

/** Who has how many of these cards, the busiest first. An empty id stands for nobody. */
export function loadOf(items: Item[], assigned: Record<number, string> = {}): { empId: string; cards: number; points: number }[] {
  const load = new Map<string, { cards: number; points: number }>()
  for (const item of items) {
    const empId = assigned[item.id!] ?? item.assigneeEmpId ?? ''
    const old = load.get(empId) ?? { cards: 0, points: 0 }
    load.set(empId, { cards: old.cards + 1, points: old.points + (item.estimationPoints ?? 0) })
  }
  return [...load].map(([empId, l]) => ({ empId, ...l })).sort((a, b) => b.cards - a.cards)
}
