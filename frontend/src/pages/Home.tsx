import { displayName, useMe } from '../auth/useMe'

export function Home() {
  const me = useMe().data
  if (!me) return null
  return (
    <>
      <h1>Welcome, {displayName(me)}</h1>
      <section aria-labelledby="departments">
        <h2 id="departments">Your departments</h2>
        {me.departments?.length ? (
          <table>
            <thead><tr><th>Department</th><th>Workspace</th></tr></thead>
            <tbody>
              {me.departments.map((d) => <tr key={`${d.workspaceId}-${d.deptId}`}><td>{d.deptName}</td><td>{d.workspaceName}</td></tr>)}
            </tbody>
          </table>
        ) : (
          <p>{me.role === 'Super-Admin' ? 'As a Super-Admin you oversee every workspace and department.' : 'You are not in a department yet. Ask your administrator.'}</p>
        )}
      </section>
    </>
  )
}
