import type { ReactNode } from 'react'

export function Hero({ place, title, children }: { place: ReactNode; title: string; children?: ReactNode }) {
  return (
    <section className="hero">
      <title>{`${title}, WorkTrack`}</title>
      <div className="wide">
        <p className="place">{place}</p>
        <h1>{title}</h1>
        {children}
      </div>
    </section>
  )
}
