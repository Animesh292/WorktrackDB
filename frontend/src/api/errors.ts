import type { components } from './schema'

export type ApiErrorBody = components['schemas']['ApiError']

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: Record<string, string>

  constructor(status: number, code: string, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

/** Accepts anything, because a proxy in front of the backend can answer with something other than its JSON. */
export function toApiError(status: number, body: unknown, retryAfter: string | null): ApiError {
  const error = (typeof body === 'object' && body !== null ? body : {}) as Partial<ApiErrorBody>
  let message = error.message ?? 'The server could not answer. Please try again.'
  // Only an address that the backend does not have gives this code. Missing projects or people have their own
  if (status === 404 && error.code === 'NOT_FOUND') message = 'The backend does not know this request. It is probably an older version than this page. Restart the backend and try again.'
  const seconds = Number(retryAfter)
  if (status === 429 && seconds > 0) {
    const minutes = Math.ceil(seconds / 60)
    message += seconds < 60 ? ` Try again in ${seconds} seconds.` : ` Try again in ${minutes} ${minutes === 1 ? 'minute' : 'minutes'}.`
  }
  return new ApiError(status, error.code ?? 'UNKNOWN', message, error.fieldErrors ?? {})
}

/** 401 also means "wrong password" on two forms. Only the other codes end the session. */
export function endsSession(status: number, code: string | undefined): boolean {
  return status === 401 && code !== 'INVALID_CREDENTIALS'
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message
  return 'The WorkTrack server cannot be reached. Check your connection and try again.'
}
