/** The sign of WorkTrack: work as a line with stations. Every status has the same place and colour on every page. */
export type Station = { label: string; count: number; tone: string }

export function Track({ stations, siding, label }: { stations: Station[]; siding?: Station & { after: number }; label: string }) {
  const last = stations.findLastIndex((s) => s.count > 0)
  return (
    <ol className="track" aria-label={label} style={{ '--stations': stations.length } as React.CSSProperties}>
      {stations.map((s, i) => (
        <li key={s.label} className={`station tone-${s.tone}${s.count ? '' : ' empty'}${i < last ? ' passed' : ''}${i === stations.length - 1 ? ' terminus' : ''}`} style={{ '--at': i + 1 } as React.CSSProperties}>
          <span className="stop">{s.count}</span>
          <span className="station-name">{s.label}</span>
        </li>
      ))}
      {siding && siding.count > 0 && (
        <li className={`station siding tone-${siding.tone}`} style={{ '--at': siding.after + 1 } as React.CSSProperties}>
          <span className="stop">{siding.count}</span>
          <span className="station-name">{siding.label}</span>
        </li>
      )}
    </ol>
  )
}
