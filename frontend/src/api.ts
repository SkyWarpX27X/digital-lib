const TOKEN_KEY = 'token'

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly detail: string,
    public readonly errors: Record<string, string> = {},
  ) {
    super(detail)
  }
}

let onUnauthorized: () => void = () => {}

export function setUnauthorizedHandler(handler: () => void) {
  onUnauthorized = handler
}

export const tokenStore = {
  get: () => sessionStorage.getItem(TOKEN_KEY),
  set: (token: string) => sessionStorage.setItem(TOKEN_KEY, token),
  clear: () => sessionStorage.removeItem(TOKEN_KEY),
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  const token = tokenStore.get()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  // FormData sets its own multipart Content-Type with the boundary
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json')

  const response = await fetch(path, { ...init, headers })

  if (response.status === 401 && token) {
    onUnauthorized()
  }
  if (!response.ok) {
    const problem = await response.json().catch(() => ({}))
    throw new ApiError(response.status, problem.detail ?? response.statusText, problem.errors ?? {})
  }
  if (response.status === 204) return undefined as T
  // files (e.g. CSV export) come back as a Blob
  return response.headers.get('Content-Type')?.includes('json') ? response.json() : response.blob() as Promise<T>
}

export const LOAD_ERROR_EVENT = 'app:load-error'

/** For loads the page does not handle itself: Layout shows a shared "could not load" alert. */
export function reportLoadError(error: unknown) {
  if (error instanceof ApiError && error.status === 401) return // onUnauthorized already sends to login
  console.error(error)
  window.dispatchEvent(new Event(LOAD_ERROR_EVENT))
}

export interface Page<T> {
  content: T[]
  page: { size: number; number: number; totalElements: number; totalPages: number }
}
