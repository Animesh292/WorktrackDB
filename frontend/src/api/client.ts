import createClient, { type Middleware } from 'openapi-fetch'
import { session } from '../auth/session'
import { endsSession, toApiError } from './errors'
import type { paths } from './schema'

const auth: Middleware = {
  onRequest({ request }) {
    const token = session.token()
    if (token) request.headers.set('Authorization', `Bearer ${token}`)
    return request
  },
  async onResponse({ request, response }) {
    if (response.ok) return
    const body: unknown = await response.json().catch(() => null)
    const error = toApiError(response.status, body, response.headers.get('Retry-After'))
    // A late answer to a request with an older token must not end the new session
    const token = session.token()
    if (token && request.headers.get('Authorization') === `Bearer ${token}` && endsSession(error.status, error.code)) {
      session.end('expired')
    }
    throw error
  },
}

export const api = createClient<paths>({ baseUrl: import.meta.env.VITE_API_URL ?? 'http://localhost:8080' })
api.use(auth)

/** Errors are thrown by the middleware, so an answer without data is unexpected. */
export async function data<T>(call: Promise<{ data?: T }>): Promise<T> {
  const result = await call
  if (result.data === undefined) throw new Error('Empty answer')
  return result.data
}
