import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { Back } from '../work/back'

export function Hero({ place, title, compact, back, children }: { place: ReactNode; title: string; compact?: boolean; back?: Back; children?: ReactNode }) {
  return (
    <section className={compact ? 'hero hero-compact' : 'hero'}>
      <title>{`${title}, WorkTrack`}</title>
      <div className="wide">
        {back && <Link className="back" to={back.to}><span aria-hidden="true">←</span> {back.label}</Link>}
        <p className="place">{place}</p>
        <h1>{title}</h1>
        {children}
      </div>
    </section>
  )
}
