const LINES = ['ready', 'in_progress', 'in_review', 'completed', 'backlog']
const GAP = 13
/* A bundle of parallel lines: in from the left, up, and out to the right. The bends share their centres, so the lines stay parallel. */
const line = (d: number) => `M-240 ${440 + d}H160A${100 + d} ${100 + d} 0 0 0 ${260 + d} 340V270A${100 - d} ${100 - d} 0 0 1 360 ${170 + d}H1400`
const MAIN = line(0)
const STOPS: [string, string, number, number][] = [
  ['Backlog', 'backlog', 100, 440], ['Ready', 'ready', 260, 305], ['In progress', 'in_progress', 410, 170], ['In review', 'in_review', 575, 170], ['Completed', 'completed', 740, 170],
]
const TICKETS = [['PAY-16', 'Payment fails on Safari'], ['APP-7', 'Speed up the first page'], ['ONB-3', 'Confirm refunds by email']]

/** Decoration of the public pages: pieces of work travel from station to station. They stand still for people who prefer that. */
export function TrackScene() {
  return (
    <svg className="scene" viewBox="0 0 860 560" aria-hidden="true">
      {LINES.map((tone, i) => <path key={tone} d={line((i - 2) * GAP)} pathLength={1} className={`rail tone-${tone}`} style={{ animationDelay: `${i * 0.12}s`, opacity: i === 2 ? 1 : 0.55 }} />)}
      {STOPS.map(([name, tone, x, y]) => (
        <g key={name} className={`tone-${tone}`}>
          {x === 260 ? <rect x={x - 36} y={y - 10} width="72" height="20" rx="10" className="scene-stop" /> : <rect x={x - 10} y={y - 36} width="20" height="72" rx="10" className="scene-stop" />}
          <text x={x === 260 ? x + 72 : x} y={x === 260 ? y + 5 : y + 62} className="scene-name">{name}</text>
        </g>
      ))}
      {TICKETS.map(([key, title], i) => (
        <g key={key} className="ticket" style={{ offsetPath: `path("${MAIN}")`, animationDelay: `${-4 - i * 10}s` }}>
          <rect x="-102" y="-31" width="204" height="62" rx="13" />
          <circle cx="-80" cy="-9" r="5" />
          <text x="-68" y="-5" className="ticket-key">{key}</text>
          <text x="-86" y="16" className="ticket-title">{title}</text>
        </g>
      ))}
    </svg>
  )
}
