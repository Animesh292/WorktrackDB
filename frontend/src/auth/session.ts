// The token is kept for this browser tab only. Closing the tab signs the person out.
const KEY = 'worktrack.token'

/** Why the last session ended, for the sign-in page. */
export type Notice = 'password-changed' | 'expired' | 'signed-out' | null

const listeners = new Set<() => void>()
let token: string | null = read()
let notice: Notice = null

function read(): string | null {
  try {
    return sessionStorage.getItem(KEY)
  } catch {
    return null
  }
}

function change(next: string | null, reason: Notice) {
  token = next
  notice = reason
  try {
    if (next) sessionStorage.setItem(KEY, next)
    else sessionStorage.removeItem(KEY)
  } catch {
    // Storage is blocked: the token then lasts until the page is reloaded
  }
  listeners.forEach((listener) => listener())
}

export const session = {
  token: () => token,
  notice: () => notice,
  start: (next: string) => change(next, null),
  end: (reason: Notice = null) => change(null, reason),
  subscribe(listener: () => void) {
    listeners.add(listener)
    return () => void listeners.delete(listener)
  },
}

// "Back" can restore a whole earlier page from the browser's memory, with the token and the data of someone who has signed out since.
globalThis.addEventListener?.('pageshow', (event) => {
  if (!(event as PageTransitionEvent).persisted || read() === token) return
  document.documentElement.hidden = true
  location.replace('/login')
})
