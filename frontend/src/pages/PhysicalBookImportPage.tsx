import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, ApiError } from '../api'
import {
  isRunning, POLL_INTERVAL_MS, statusBadge, statusLabel,
  type ImportError, type ImportStatus, type JobStarted,
} from '../batchJobs'
import Layout from '../components/Layout'
import Pagination, { usePage, usePageData } from '../components/Pagination'
import { useTitle } from '../useTitle'

/** Status of the import at `url`, re-read every 2 s while the job runs (counters grow after each chunk). */
function useImportStatus(url: string | null) {
  const [status, setStatus] = useState<ImportStatus | null>(null)
  useEffect(() => {
    setStatus(null)
    if (url === null) return
    let cancelled = false
    let timer: ReturnType<typeof setTimeout>
    const poll = async () => {
      try {
        const next = await api<ImportStatus>(url)
        if (cancelled) return
        setStatus(next)
        if (isRunning(next.status)) timer = setTimeout(poll, POLL_INTERVAL_MS)
      } catch {
        // a lost request must not stop polling: the job keeps running on the server
        if (!cancelled) timer = setTimeout(poll, POLL_INTERVAL_MS)
      }
    }
    poll()
    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [url])
  return status
}

export default function PhysicalBookImportPage() {
  useTitle('Імпорт фізичних книг')
  const [file, setFile] = useState<File | null>(null)
  const [executionId, setExecutionId] = useState<number | null>(null)
  const [starting, setStarting] = useState(false)
  const [error, setError] = useState<string>()

  const statusUrl = executionId === null ? null : `/api/v1/physical-books/import/${executionId}`
  const status = useImportStatus(statusUrl)
  const running = starting || (status !== null && isRunning(status.status)) || (executionId !== null && status === null)
  const finished = status !== null && !isRunning(status.status)
  const [page, setPage] = usePage(String(executionId))
  const [errors] = usePageData<ImportError>(finished ? `${statusUrl}/errors?page=${page}` : null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (!file) return
    setStarting(true)
    setError(undefined)
    try {
      const body = new FormData()
      body.append('file', file)
      const started = await api<JobStarted>('/api/v1/physical-books/import', { method: 'POST', body })
      setExecutionId(started.executionId)
    } catch (err) {
      if (!(err instanceof ApiError)) throw err
      setError(err.status === 413 ? 'Файл завеликий' : err.detail)
    } finally {
      setStarting(false)
    }
  }

  return (
    <Layout>
      <nav className="breadcrumbs"><Link to="/physical-books">Фізичні книги</Link> / Імпорт з CSV</nav>
      <div className="page-header">
        <div>
          <h1 className="page-title">Імпорт з CSV</h1>
          <p className="page-subtitle">Масове додавання записів загального каталогу</p>
        </div>
      </div>
      {error && <div className="alert alert--error" role="alert">{error}</div>}

      <form className="card form-card__body" onSubmit={handleSubmit}>
        <div className="field">
          <label className="field__label" htmlFor="import-file">Файл CSV</label>
          <input id="import-file" className="input" type="file" accept=".csv,text/csv" disabled={running}
                 onChange={e => setFile(e.target.files?.[0] ?? null)} />
          <p className="field__hint">
            UTF-8, роздільник «;», перший рядок — заголовки, кілька авторів — через «|», до 10 МБ.{' '}
            <a href="/physical-books-template.csv" download>Завантажити шаблон</a>
          </p>
          <p className="field__hint">
            Рядки з помилками пропускаються (показані нижче), дублікати наявних книг — теж.
            Якщо помилок більше 50, імпорт зупиняється.
          </p>
        </div>
        <button className="btn btn--primary" type="submit" disabled={!file || running}>
          {running ? 'Імпортую…' : 'Імпортувати'}
        </button>
      </form>

      {status && (
        <div className="card form-card__body" role="status" aria-live="polite">
          <p>Стан: <span className={statusBadge(status.status)}>{statusLabel(status.status)}</span></p>
          <p>
            Прочитано: {status.readCount} · Збережено: {status.writeCount} · Дублікатів: {status.duplicateCount}
            {' '}· З помилками: {status.skipCount}
          </p>
          {status.status === 'FAILED' &&
            <div className="alert alert--error">Імпорт зупинено: забагато помилок або файл пошкоджено. Збережені рядки лишаються в каталозі.</div>}
        </div>
      )}

      {finished && errors && errors.page.totalElements > 0 && (
        <>
          <h2>Пропущені рядки</h2>
          <div className="card">
            <table className="table">
              <thead>
              <tr>
                <th>Рядок</th>
                <th>Причина</th>
                <th>Вміст</th>
              </tr>
              </thead>
              <tbody>
              {errors.content.map(row => (
                <tr key={row.lineNumber}>
                  <td className="table__primary">{row.lineNumber}</td>
                  <td>{row.reason}</td>
                  <td><code>{row.rawLine}</code></td>
                </tr>
              ))}
              </tbody>
            </table>
          </div>
          <Pagination page={errors.page} onChange={setPage} />
        </>
      )}
    </Layout>
  )
}
