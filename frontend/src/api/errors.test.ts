import { describe, expect, it } from 'vitest'
import { ApiError, endsSession, errorMessage, toApiError } from './errors'

describe('toApiError', () => {
  it('explains a backend that is older than the page, but not a missing project', () => {
    expect(toApiError(404, { code: 'NOT_FOUND', message: 'Not Found' }, null).message).toContain('Restart the backend')
    expect(toApiError(404, { code: 'PROJECT_NOT_FOUND', message: 'Project not found' }, null).message).toBe('Project not found')
  })

  it('keeps the code, the message and the field errors of the backend', () => {
    const error = toApiError(400, { code: 'VALIDATION_FAILED', message: 'Request validation failed', fieldErrors: { name: 'must not be blank' } }, null)
    expect(error).toMatchObject({ status: 400, code: 'VALIDATION_FAILED', message: 'Request validation failed', fieldErrors: { name: 'must not be blank' } })
  })

  it.each([null, 'Bad Gateway', 7])('survives an answer that is not the error body: %s', (body) => {
    expect(toApiError(502, body, null)).toMatchObject({ status: 502, code: 'UNKNOWN', fieldErrors: {} })
  })

  it.each([['30', '30 seconds'], ['60', '1 minute.'], ['61', '2 minutes']])('tells how long to wait after %s seconds', (header, text) => {
    expect(toApiError(429, { message: 'Too many attempts.' }, header).message).toContain(text)
  })

  it('does not invent a waiting time', () => {
    expect(toApiError(429, { message: 'Too many attempts.' }, null).message).toBe('Too many attempts.')
  })
})

describe('endsSession', () => {
  it.each([[401, 'INVALID_CREDENTIALS', false], [401, 'UNAUTHENTICATED', true], [401, undefined, true], [403, 'PASSWORD_CHANGE_REQUIRED', false]])(
    '%s %s: %s', (status, code, expected) => expect(endsSession(status, code)).toBe(expected))
})

it('explains a failed connection without technical details', () => {
  expect(errorMessage(new TypeError('Failed to fetch'))).toContain('cannot be reached')
  expect(errorMessage(new ApiError(404, 'NOT_FOUND', 'Project not found'))).toBe('Project not found')
})
