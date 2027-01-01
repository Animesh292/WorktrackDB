import { Area, AreaChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { HEALTH, HEALTHS } from '../work/health'
import { shortDate } from '../work/dates'

/* The only file that uses the chart library. It is loaded after the page, so the figures never wait for it. */

export const CREATED = '#4a5fe0'
export const FINISHED = '#0a9b6e'
type Week = { weekStart?: string; created?: number; completed?: number }

const still = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches

function Tip({ active, payload, title }: { active?: boolean; payload?: readonly { payload?: Week }[]; title: (w: Week) => string }) {
  const week = payload?.[0]?.payload
  if (!active || !week) return null
  return (
    <div className="chart-tip">
      <strong>{title(week)}</strong>
      <span><i style={{ background: FINISHED }} />{week.completed} finished</span>
      <span><i style={{ background: CREATED }} />{week.created} added</span>
    </div>
  )
}

export function FlowChart({ weeks }: { weeks: Week[] }) {
  return (
    <ResponsiveContainer width="100%" height={300}>
      <AreaChart accessibilityLayer={false} data={weeks} margin={{ top: 8, right: 12, bottom: 0, left: -18 }}>
        <defs>
          {[['added', CREATED], ['finished', FINISHED]].map(([id, color]) => (
            <linearGradient key={id} id={`flow-${id}`} x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor={color} stopOpacity={0.28} /><stop offset="1" stopColor={color} stopOpacity={0.02} /></linearGradient>
          ))}
        </defs>
        <CartesianGrid vertical={false} stroke="#e6e8f4" />
        <XAxis dataKey="weekStart" tickFormatter={shortDate} tickLine={false} axisLine={false} tick={{ fill: '#565d7e', fontSize: 13 }} minTickGap={28} />
        <YAxis allowDecimals={false} tickLine={false} axisLine={false} tick={{ fill: '#565d7e', fontSize: 13 }} />
        <Tooltip cursor={{ stroke: '#8088ad', strokeDasharray: '3 3' }} content={<Tip title={(w) => `Week of ${shortDate(w.weekStart!)}`} />} />
        <Area type="monotone" dataKey="created" stroke={CREATED} strokeWidth={2.5} fill="url(#flow-added)" activeDot={{ r: 5, stroke: '#fff', strokeWidth: 2 }} isAnimationActive={!still()} animationDuration={900} />
        <Area type="monotone" dataKey="completed" stroke={FINISHED} strokeWidth={2.5} fill="url(#flow-finished)" activeDot={{ r: 5, stroke: '#fff', strokeWidth: 2 }} isAnimationActive={!still()} animationDuration={900} animationBegin={150} />
      </AreaChart>
    </ResponsiveContainer>
  )
}

export function HealthRing({ counts }: { counts: Record<string, number> }) {
  const slices = HEALTHS.map((h) => ({ health: h, value: counts[h] ?? 0 })).filter((s) => s.value > 0)
  return (
    <ResponsiveContainer width="100%" height="100%">
      <PieChart accessibilityLayer={false}>
        <Pie data={slices} dataKey="value" nameKey="health" innerRadius="74%" outerRadius="100%" startAngle={90} endAngle={-270} paddingAngle={slices.length > 1 ? 2.5 : 0} cornerRadius={4} stroke="none" isAnimationActive={!still()} animationDuration={800} rootTabIndex={-1}>
          {slices.map((s) => <Cell key={s.health} fill={HEALTH[s.health].color} />)}
        </Pie>
      </PieChart>
    </ResponsiveContainer>
  )
}
