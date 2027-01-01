// The lines run far past the drawing, so that they reach the edges of a wide and a narrow panel
const LINES = [
  { d: 'M-1000 70 H230 C320 70 320 180 410 180 H1800', tone: 'ready', stops: [[120, 70], [520, 180]], seconds: 46, start: 20.5 },
  { d: 'M-1000 300 H150 C250 300 250 180 350 180 H1800', tone: 'in_progress', stops: [[90, 300], [680, 180]], seconds: 38, start: 16 },
  { d: 'M-1000 440 H330 C430 440 430 310 530 310 H1800', tone: 'in_review', stops: [[210, 440], [620, 310]], seconds: 54, start: 25 },
  { d: 'M-1000 560 H460 C560 560 560 430 660 430 H1800', tone: 'completed', stops: [[330, 560], [740, 430]], seconds: 60, start: 29.5 },
]

/** Decoration of the public pages: pieces of work travelling along their lines. It stands still for people who prefer that. */
export function TrackScene() {
  return (
    <svg className="scene" viewBox="0 30 800 570" aria-hidden="true">
      {LINES.map((line) => <path key={line.d} d={line.d} className={`rail tone-${line.tone}`} />)}
      {LINES.flatMap((line) => line.stops.map(([x, y]) => <circle key={`${x}-${y}`} cx={x} cy={y} r="15" className={`scene-stop tone-${line.tone}`} />))}
      {LINES.map((line) => (
        <rect key={line.d} x="-27" y="-11" width="54" height="22" rx="11" className={`train tone-${line.tone}`} style={{ offsetPath: `path("${line.d}")`, animationDuration: `${line.seconds}s`, animationDelay: `-${line.start}s` }} />
      ))}
    </svg>
  )
}
