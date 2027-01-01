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
