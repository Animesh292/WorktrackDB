import { useEffect, useRef, useState } from 'react'

const still = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches

/** A figure that runs to its value. It starts from the last one, so a refreshed page shows what changed. */
export function CountUp({ value, suffix = '' }: { value: number; suffix?: string }) {
  const [shown, setShown] = useState(() => (still() ? value : 0))
  const from = useRef(shown)
  useEffect(() => {
    if (still()) return setShown(value)
    const begin = performance.now()
    const start = from.current
    let frame = requestAnimationFrame(function step(now) {
      const t = Math.min(1, (now - begin) / 700)
      const next = Math.round(start + (value - start) * (1 - (1 - t) ** 3))
      from.current = next
      setShown(next)
      if (t < 1) frame = requestAnimationFrame(step)
    })
    return () => cancelAnimationFrame(frame)
  }, [value])
  return <><span aria-hidden="true">{shown}{suffix}</span><span className="sr-only">{value}{suffix}</span></>
}
