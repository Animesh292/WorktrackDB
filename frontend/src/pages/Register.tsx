import { useState, type FormEvent } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api, data } from '../api/client'
import { ApiError } from '../api/errors'
import { ErrorNote, Field, SelectField } from '../components/ui'

const EMPTY = { firstName: '', lastName: '', workEmail: '', phoneNumber: '', gender: '', birthDate: '', experience: '', workspaceId: '', departmentId: '' }

export function Register() {
  const [form, setForm] = useState(EMPTY)
  const workspaces = useQuery({ queryKey: ['active-workspaces'], queryFn: () => data(api.GET('/workspaces/active')) })
  const workspaceId = Number(form.workspaceId)
  const departments = useQuery({
    queryKey: ['active-departments', workspaceId],
    queryFn: () => data(api.GET('/workspace/{workspaceId}/departments', { params: { path: { workspaceId } } })),
    enabled: workspaceId > 0,
  })

  const register = useMutation({
    mutationFn: () =>
      data(api.POST('/register', {
        body: { ...form, workEmail: form.workEmail.trim(), workspaceId, experience: form.experience === '' ? undefined : Number(form.experience) },
      })),
  })

  const fields = register.error instanceof ApiError ? register.error.fieldErrors : {}
  const bind = (name: keyof typeof EMPTY) => ({
    name,
    value: form[name],
    error: fields[name],
    onChange: (e: { target: { value: string } }) => setForm((old) => ({ ...old, [name]: e.target.value })),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    register.mutate()
  }

  if (register.data) {
    const id = register.data.registrationUUID ?? ''
    return (
      <section className="card">
        <h1>Registration sent</h1>
        <p>An administrator will review it. Keep this number, you need it to check the status:</p>
        <p className="code" data-testid="registration-id">{id}</p>
        <p className="links"><Link to={`/registration/${id}`}>Check the status</Link><Link to="/login">Back to sign in</Link></p>
      </section>
    )
  }

  return (
    <form className="card card-wide" onSubmit={submit}>
      <title>Register, WorkTrack</title>
      <h1>Register as an employee</h1>
      <ErrorNote error={register.error} />
      <ErrorNote error={workspaces.error ?? departments.error} onRetry={() => void (workspaces.error ? workspaces : departments).refetch()} />
      <div className="grid">
        <Field label="First name" autoComplete="given-name" required maxLength={255} {...bind('firstName')} />
        <Field label="Last name" autoComplete="family-name" required maxLength={255} {...bind('lastName')} />
        <Field label="Work email" type="email" autoComplete="email" required maxLength={255} {...bind('workEmail')} />
        <Field label="Phone number" type="tel" autoComplete="tel" required maxLength={50} {...bind('phoneNumber')} />
        <SelectField label="Gender" required {...bind('gender')}>
          <option value="">Choose</option>
          <option>Female</option>
          <option>Male</option>
          <option>Other</option>
        </SelectField>
        <Field label="Date of birth" type="date" autoComplete="bday" required {...bind('birthDate')} />
        <SelectField label="Workspace" required {...bind('workspaceId')} disabled={workspaces.isPending}
          onChange={(e) => setForm((old) => ({ ...old, workspaceId: e.target.value, departmentId: '' }))}>
          <option value="">Choose a workspace</option>
          {workspaces.data?.map((w) => <option key={w.workspaceId} value={w.workspaceId}>{w.workspaceName}</option>)}
        </SelectField>
        <SelectField label="Department" required {...bind('departmentId')} disabled={!departments.data}
          hint={departments.data?.length === 0 ? 'This workspace has no active department' : undefined}>
          <option value="">{workspaceId > 0 ? 'Choose a department' : 'Choose a workspace first'}</option>
          {departments.data?.map((d) => <option key={d.departmentId} value={d.departmentId}>{d.departmantName}</option>)}
        </SelectField>
        <Field label="Years of experience (optional)" type="number" min={0} max={80} step="any" {...bind('experience')} />
      </div>
      <button type="submit" disabled={register.isPending}>{register.isPending ? 'Sending…' : 'Send registration'}</button>
      <p className="links"><Link to="/login">Back to sign in</Link></p>
    </form>
  )
}
