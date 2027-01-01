/** A date without a time must not move to the day before in time zones behind UTC. */
const parse = (date: string) => new Date(`${date}T00:00:00`)

export function shortDate(date: string): string {
  return parse(date).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })
}

export function longDate(date: string): string {
  return parse(date).toLocaleDateString(undefined, { day: 'numeric', month: 'long', year: 'numeric' })
}
