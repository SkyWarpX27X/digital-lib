import { useCallback, useEffect, useRef, useState, type Dispatch, type SetStateAction } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api, reportLoadError, type Page } from '../api'

/**
 * Current page (0-based) kept in the URL as `?page=N` (1-based), so Back and links work.
 * Goes back to the first page when `resetKey` (the filter query) changes.
 */
export function usePage(resetKey: string): [number, (page: number) => void] {
  const [params, setParams] = useSearchParams()
  const page = Math.max(0, (Number(params.get('page')) || 1) - 1)

  const setPage = useCallback((next: number, replace = false) => setParams(current => {
    const updated = new URLSearchParams(current)
    if (next > 0) updated.set('page', String(next + 1))
    else updated.delete('page')
    return updated
  }, { replace }), [setParams])

  const lastKey = useRef(resetKey)
  useEffect(() => {
    if (lastKey.current === resetKey) return
    lastKey.current = resetKey
    setPage(0, true)
  }, [resetKey, setPage])

  return [page, setPage]
}

/** `value`, updated 300 ms after it stops changing. */
export function useDebounced<T>(value: T, delay = 300): T {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(timer)
  }, [value, delay])
  return debounced
}

/** Loads a page from `url` (`null` — load nothing); a late answer to an older URL never overwrites a newer one. */
export function usePageData<T>(url: string | null): [Page<T> | null, Dispatch<SetStateAction<Page<T> | null>>] {
  const [data, setData] = useState<Page<T> | null>(null)
  useEffect(() => {
    if (url === null) return
    let stale = false
    api<Page<T>>(url).then(result => { if (!stale) setData(result) }).catch(reportLoadError)
    return () => { stale = true }
  }, [url])
  return [data, setData]
}

export default function Pagination({ page, onChange }: { page: Page<unknown>['page']; onChange: (page: number) => void }) {
  const { number, totalPages, totalElements } = page
  return (
    <nav className="filters pagination" aria-label="Сторінки">
      <span className="field__hint">Знайдено: {totalElements}</span>
      {totalPages > 1 && (
        <>
          <button className="btn btn--secondary" type="button" disabled={number === 0} onClick={() => onChange(number - 1)}>
            ← Попередня
          </button>
          <span className="field__hint">Сторінка {number + 1} з {totalPages}</span>
          <button className="btn btn--secondary" type="button" disabled={number + 1 >= totalPages}
                  onClick={() => onChange(number + 1)}>
            Наступна →
          </button>
        </>
      )}
    </nav>
  )
}
