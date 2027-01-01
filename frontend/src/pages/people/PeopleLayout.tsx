import { NavLink, Outlet } from 'react-router'
import { useMe } from '../../auth/useMe'
import { Hero } from '../../components/Hero'

export function PeopleLayout() {
  const me = useMe().data
  if (me?.role === 'Staff') return <Hero place="People" title="Only administrators can open this page" />
  return (
    <>
      <Hero place={me?.role === 'Super-Admin' ? 'Whole organisation' : me?.departments?.map((d) => d.deptName).join(', ')} title="People" />
      <nav className="tabs" aria-label="People">
        <div className="wide">
          <NavLink to="." end>Applications</NavLink>
          <NavLink to="employees">Employees</NavLink>
        </div>
      </nav>
      <div className="wide page"><Outlet /></div>
    </>
  )
}
