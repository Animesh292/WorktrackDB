import { Link } from 'react-router'
import { useHere } from '../work/back'
import { shortDate } from '../work/dates'
import { points, PRIORITY_LABEL, TYPE_LABEL, type Item } from '../work/item'
import { useNames } from '../work/names'
import { STATUS_LABEL } from '../work/status'

export function ItemRow({ item, children }: { item: Item; children?: React.ReactNode }) {
  const names = useNames(item.projectId)
  const here = useHere()
  return (
    <li className="item-row">
      <span className={`status tone-${item.status?.toLowerCase()}`}>{item.status && STATUS_LABEL[item.status]}</span>
      <div>
        <Link to={`/projects/${item.projectId}/work-items/${item.id}`} state={here}>{item.title}</Link>
        <span>{[item.itemKey, item.type && TYPE_LABEL[item.type], item.priority && `${PRIORITY_LABEL[item.priority]} priority`, item.estimationPoints != null && points(item.estimationPoints)].filter(Boolean).join(', ')}</span>
      </div>
      <span className="when">{item.assigneeEmpId ? names.of(item.assigneeEmpId) : 'Unassigned'}{item.dueDate && `, due ${shortDate(item.dueDate)}`}</span>
      {children}
    </li>
  )
}
