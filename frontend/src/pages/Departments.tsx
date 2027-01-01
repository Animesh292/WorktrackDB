import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../api/client'
import { ErrorNote, Loading, Pager, usePage } from '../components/ui'
import { personName } from '../work/names'

/** For a Super-Admin. The backend refuses everyone else. */
export function Departments() {
  const page = usePage()
  const departments = useQuery({ queryKey: ['dashboard', 'organisation', 'departments', page], queryFn: () => data(api.GET('/dashboards/super-admin/departments', { params: { query: { page, size: 20 } } })) })
  return (
    <div className="wide page">
      <title>Departments, WorkTrack</title>
      <div className="title-row"><h1>Departments</h1></div>
      <ErrorNote error={departments.error} onRetry={() => void departments.refetch()} />
      {departments.isPending && <Loading />}
      {departments.data && (
        <div className="scroll">
          <table>
            <thead><tr><th>Department</th><th>Workspace</th><th>Head</th><th className="num">People</th><th className="num">Open projects</th><th className="num">In review</th><th className="num">Blocked</th><th className="num">Overdue</th></tr></thead>
            <tbody>
              {departments.data.content?.map((d) => (
                <tr key={`${d.workspaceId}-${d.deptId}`}>
                  <th scope="row"><Link to={`/?department=${d.workspaceId}:${d.deptId}`}>{d.deptName}</Link></th><td>{d.workspaceName}</td>
                  <td>{personName({ empId: d.departmentHeadEmpId, firstName: d.departmentHeadFirstName, lastName: d.departmentHeadLastName }) || 'None'}</td>
                  <td className="num">{d.employees}</td><td className="num">{d.openProjects}</td><td className="num">{d.pendingReviews}</td>
                  <td className={`num ${d.blockedItems ? 'alarm' : ''}`}>{d.blockedItems}</td><td className={`num ${d.overdueItems ? 'alarm' : ''}`}>{d.overdueItems}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {departments.data && <Pager data={departments.data} />}
    </div>
  )
}
