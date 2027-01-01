import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { api, data } from '../api/client'
import { ErrorNote, Field, Loading } from '../components/ui'

const EXPLANATION = {
  Pending: 'An administrator has not decided yet.',
  Approved: 'You can sign in with the temporary password that your administrator gives you.',
  Rejected: 'The application was not accepted. Ask your administrator if you think this is a mistake.',
}

export function TrackRegistration() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const [input, setInput] = useState(id)
  const registration = useQuery({
    queryKey: ['registration', id],
    queryFn: () => data(api.GET('/register/{registrationID}', { params: { path: { registrationID: id } } })),
    enabled: id !== '',
    staleTime: 0,
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    const next = input.trim()
    if (next === id) void registration.refetch()
    else void navigate(`/registration/${encodeURIComponent(next)}`)
  }

  const status = registration.data?.Status
  return (
    <form className="card" onSubmit={submit}>
      <title>Check a registration, WorkTrack</title>
      <h1>Check a registration</h1>
      <Field label="Registration number" required value={input} onChange={(e) => setInput(e.target.value)} />
      <button type="submit" disabled={registration.isFetching}>Check</button>
      {registration.isLoading && <Loading />}
      <ErrorNote error={registration.error} />
      {status && !registration.error && <p className="note" role="status"><span><strong>{status}.</strong> {EXPLANATION[status]}</span></p>}
      <p className="links"><Link to="/login">Back to sign in</Link></p>
    </form>
  )
}
