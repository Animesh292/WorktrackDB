/** The API sends times without a zone. The server runs in UTC, see docs/FRONTEND_INTEGRATION.md. */
export function parseTime(value: string): Date {
  return new Date(/(Z|[+-]\d\d:\d\d)$/.test(value) ? value : `${value}Z`)
}

export function timeAgo(value: string, now = new Date()): string {
  const minutes = Math.floor((now.getTime() - parseTime(value).getTime()) / 60_000)
  if (minutes < 1) return 'Just now'
  if (minutes < 60) return `${minutes} min ago`
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)} h ago`
  return parseTime(value).toLocaleString(undefined, { day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit' })
}

const IST = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Kolkata', day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit', second: '2-digit', hour12: true })

/** The exact moment in Indian time, wherever the reader is. The audit log uses one clock for everyone. */
export function istTime(value: string): string {
  const part = Object.fromEntries(IST.formatToParts(parseTime(value)).map((p) => [p.type, p.value]))
  return `${part.day} ${part.month} ${part.year}, ${part.hour}:${part.minute}:${part.second} ${part.dayPeriod?.toLowerCase()} IST`
}

/** The start of a day in Indian time, as the API expects it: in UTC and without a zone. */
export function startOfIstDay(date: string, daysLater = 0): string {
  return new Date(Date.parse(`${date}T00:00:00+05:30`) + daysLater * 86_400_000).toISOString().slice(0, 19)
}

/** The time that is left, to the second, rounded down. */
export function timeLeft(until: string, now = new Date()): string {
  const seconds = Math.max(0, Math.floor((parseTime(until).getTime() - now.getTime()) / 1000))
  const two = (n: number) => String(n).padStart(2, '0')
  const [h, min, s] = [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
  return h ? `${h} h ${two(min)} min ${two(s)} s` : min ? `${min} min ${two(s)} s` : `${s} s`
}
