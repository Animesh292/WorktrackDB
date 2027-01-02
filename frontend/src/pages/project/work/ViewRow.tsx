import type { ReactNode } from 'react'
import { HeatLegend } from './WorkCard'

/** One line above the cards: what to do here, its tools and the meaning of the colours. */
export function ViewRow({ text, legend, children }: { text: string; legend?: boolean; children?: ReactNode }) {
  return (
    <div className="view-row">
      <p>{text}</p>
      {children}
      {legend && <HeatLegend />}
    </div>
  )
}
