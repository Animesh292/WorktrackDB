/** A date without a time must not move to the day before in time zones behind UTC. */
const parse = (date: string) => new Date(`${date}T00:00:00`)

export function shortDate(date: string): string {
  return parse(date).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })
}

export function longDate(date: string): string {
  return parse(date).toLocaleDateString(undefined, { day: 'numeric', month: 'long', year: 'numeric' })
}

/** The last day of a period that begins on `start`. The 31st moves to the end of a shorter month. */
export function endOf(start: string, { days = 0, months = 0 }: { days?: number; months?: number }): string {
  const [y = 0, m = 1, d = 1] = start.split('-').map(Number)
  const last = new Date(Date.UTC(y, m + months, 0)).getUTCDate()
  const end = d > last ? new Date(Date.UTC(y, m - 1 + months, last)) : new Date(Date.UTC(y, m - 1 + months, d + days - 1))
  return end.toISOString().slice(0, 10)
}
