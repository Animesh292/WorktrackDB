import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { Avatar } from '../../../components/Person'
import { useHere } from '../../../work/back'
import { HEAT, heatOf } from '../../../work/heat'
import { PRIORITY_LABEL, TYPE_LABEL, type Item, type ItemType } from '../../../work/item'
import type { Names } from '../../../work/names'
import { localToday } from '../../../work/sprint'
import { STATUS_LABEL } from '../../../work/status'

const SHAPE: Record<ItemType, string> = {
  MISSION: 'M8 1.5 14.500 8 8 14.500 1.500 8Z', CAPABILITY: 'M2 5h12v8H2ZM5.500 5V2.500h5V5', USER_OUTCOME: 'M8 2.500a2.800 2.800 0 1 1 0 5.600 2.800 2.800 0 0 1 0-5.600M2.500 14c.6-3 2.700-4 5.500-4s4.900 1 5.500 4',
  WORK_ITEM: 'M2.500 2.500h11v11h-11ZM5 8.200l2.200 2.200L11.200 6', ACTION_STEP: 'M3 8h9M8.500 4.200 12.300 8l-3.800 3.800', DEFECT: 'M8 2 14.500 13.500h-13ZM8 6.500v3M8 11.400v.2',
  DISCOVERY: 'M7 2.500a4.500 4.500 0 1 1 0 9 4.500 4.500 0 0 1 0-9M10.300 10.300 14 14', ENHANCEMENT: 'M8 13.500v-11M3.800 6.700 8 2.500l4.200 4.200', CHECKPOINT: 'M4 14.500v-12h8.500l-2 3 2 3H4',
}

export function TypeIcon({ type }: { type: ItemType }) {
  return <svg className="type-icon" viewBox="0 0 16 16" aria-hidden="true"><path d={SHAPE[type]} fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" /></svg>
}

type CardProps = { item: Item; names: Names; withStatus?: boolean; onAssign?: () => void; children?: ReactNode }

/** One work item. The colour joins priority, deadline and progress, and the words on the card say the same. */
export function WorkCard({ item, names, withStatus, onAssign, children }: CardProps) {
  const here = useHere()
  const { heat, progress, gone, text } = heatOf(item, localToday())
  const percent = Math.round(progress * 100)
  const assignee = item.assigneeEmpId ? names.of(item.assigneeEmpId) : ''
  const who = <><Avatar name={assignee} /><span className="card-who-name">{assignee || (onAssign ? 'Assign' : 'Unassigned')}</span></>
  return (
    <div className={`work-card heat-${heat}`}>
      <p className="card-top">
        {item.type && <span className="card-type" title={TYPE_LABEL[item.type]}><TypeIcon type={item.type} /><span>{TYPE_LABEL[item.type]}</span></span>}
        <span>{item.itemKey}</span>
        {item.priority && <span className={`severity severity-${item.priority.toLowerCase()}`}>{PRIORITY_LABEL[item.priority]}<span className="sr-only"> priority</span></span>}
      </p>
      <Link className="card-title" draggable={false} to={`/projects/${item.projectId}/work-items/${item.id}`} state={here}>{item.title}</Link>
      <div className="gauge" title={gone === null ? `${percent}% of the work done` : `${percent}% of the work done, ${Math.round(gone * 100)}% of the time gone`}>
        <i style={{ width: `${percent}%` }} />
        {gone !== null && <b style={{ left: `${gone * 100}%` }} />}
      </div>
      <div className="card-line">
      <p className="card-facts">
        {withStatus && item.status && <span className={`status tone-${item.status.toLowerCase()}`}>{STATUS_LABEL[item.status]}</span>}
        <span className="card-due"><span className="sr-only">{HEAT[heat].label}: </span>{text}</span>
        {Boolean(item.partsTotal) && <span>{item.partsDone} of {item.partsTotal} parts</span>}
        {item.estimationPoints != null && <span>{item.estimationPoints} {item.estimationPoints === 1 ? 'pt' : 'pts'}</span>}
      </p>
      {children}
      </div>
      <div className="card-foot">
        {onAssign
          ? <button type="button" className="card-who" title={assignee ? 'Change assignee' : 'Assign somebody'} onClick={onAssign}>{who}<span className="sr-only">{assignee ? `, change the assignee of ${item.itemKey}` : ` somebody to ${item.itemKey}`}</span></button>
          : <span className="card-who">{who}</span>}
      </div>
    </div>
  )
}

export function HeatLegend() {
  return (
    <details className="heat-legend">
      <summary>What the colours mean</summary>
      <p>Priority, deadline and progress together. Bar: work done. Line: time used. Line ahead of the bar: behind.</p>
      <dl>{Object.entries(HEAT).map(([heat, { label, meaning }]) => <div key={heat}><dt><i className={`heat-${heat}`} aria-hidden="true" />{label}</dt><dd>{meaning}</dd></div>)}</dl>
    </details>
  )
}
