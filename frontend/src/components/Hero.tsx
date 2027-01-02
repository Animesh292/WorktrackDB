import type { ReactNode } from 'react'

export function Hero({ place, title, compact, children }: { place: ReactNode; title: string; compact?: boolean; children?: ReactNode }) {
  return (
    <section className={compact ? 'hero hero-compact' : 'hero'}>
      <title>{`${title}, WorkTrack`}</title>
      <div className="wide">
        <p className="place">{place}</p>
        <h1>{title}</h1>
        {children}
      </div>
    </section>
  )
}
