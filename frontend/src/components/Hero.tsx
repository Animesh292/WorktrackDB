import type { ReactNode } from 'react'
import { Link } from 'react-router'
import type { Back } from '../work/back'

export function Hero({ place, title, compact, back, mark, children }: { mark?: ReactNode; place: ReactNode; title: string; compact?: boolean; back?: Back; children?: ReactNode }) {
  const head = <><p className="place">{place}</p><h1>{title}</h1>{children}</>
  return (
    <section className={compact ? 'hero hero-compact' : 'hero'}>
      <title>{`${title}, WorkTrack`}</title>
      <div className="wide">
        {back && <Link className="back" to={back.to}><span aria-hidden="true">←</span> {back.label}</Link>}
        {mark ? <div className="hero-line">{mark}<div>{head}</div></div> : head}
      </div>
    </section>
  )
}
