import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { api, ApiError } from '../api'
import { useAuth } from '../auth/AuthContext'
import BookCover from '../components/BookCover'
import BookFilters from '../components/BookFilters'
import Layout from '../components/Layout'
import Pagination, { usePage, usePageData } from '../components/Pagination'
import { isRunning, POLL_INTERVAL_MS, type ExportStatus, type JobStarted } from '../batchJobs'
import type { DigitizedBook } from '../digitizedBooks'
import { useTitle } from '../useTitle'

export const EDITOR_ROLES = ['DIGITAL_ARCHIVE_DEPARTMENT', 'BOOK_DELIVERY_DEPARTMENT', 'ADMIN'] as const

function booksWord(count: number) {
  const mod10 = count % 10
  const mod100 = count % 100
  if (mod10 === 1 && mod100 !== 11) return 'книга'
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'книги'
  return 'книг'
}

export default function DigitizedBooksPage() {
  useTitle('Оцифровані книги')
  const { hasAnyRole } = useAuth()
  const location = useLocation()
  const [message, setMessage] = useState<string | undefined>(location.state?.message)
  const [error, setError] = useState<string>()
  const [query, setQuery] = useState('')
  // sorted on the server, so the order spans the whole catalog, not just the current page
  const [sort, setSort] = useState('publishingYear,desc')
  const filters = new URLSearchParams(query)
  filters.set('sort', sort)
  const [page, setPage] = usePage(filters.toString())
  filters.set('page', String(page))
  const [data, setData] = usePageData<DigitizedBook>(`/api/v1/digitized-books?${filters}`)
  const books = data?.content
  const total = data?.page.totalElements ?? 0

  const canEdit = hasAnyRole(...EDITOR_ROLES)
  const canDelete = hasAnyRole('ADMIN')

  const [exporting, setExporting] = useState(false)

  const handleExport = async () => {
    setExporting(true)
    setError(undefined)
    try {
      const { executionId } = await api<JobStarted>('/api/v1/digitized-books/export', { method: 'POST' })
      const url = `/api/v1/digitized-books/export/${executionId}`
      let status: ExportStatus
      do {
        await new Promise(resolve => setTimeout(resolve, POLL_INTERVAL_MS))
        status = await api<ExportStatus>(url)
      } while (isRunning(status.status))
      if (status.status !== 'COMPLETED') {
        setError('Не вдалося експортувати каталог')
        return
      }
      const file = await api<Blob>(`${url}/file`)
      const link = document.createElement('a')
      link.href = URL.createObjectURL(file)
      link.download = `digitized-books-${new Date().toISOString().slice(0, 10)}.csv`
      link.click()
      URL.revokeObjectURL(link.href)
      setMessage(`Експортовано книг: ${status.writeCount}`)
    } catch (e) {
      if (!(e instanceof ApiError)) throw e
      setError(e.detail)
    } finally {
      setExporting(false)
    }
  }

  const handleDelete = async (book: DigitizedBook) => {
    if (!confirm(`Видалити «${book.name}»?`)) return
    try {
      await api<void>(`/api/v1/digitized-books/${book.id}`, { method: 'DELETE' })
      setData(current => current && {
        content: current.content.filter(b => b.id !== book.id),
        page: { ...current.page, totalElements: current.page.totalElements - 1 },
      })
      setMessage('Книгу видалено')
      setError(undefined)
    } catch (e) {
      if (!(e instanceof ApiError)) throw e
      setError(e.detail)
    }
  }

  return (
    <Layout>
      <div className="page-header">
        <div>
          <h1 className="page-title">Оцифровані книги</h1>
          {data && <p className="page-subtitle">{query ? 'Знайдено' : 'У цифровому фонді'}: {total} {booksWord(total)}</p>}
        </div>
        {canEdit && (
          <div className="filters">
            <button className="btn btn--secondary" type="button" disabled={exporting} onClick={handleExport}>
              {exporting ? 'Експортую…' : 'Експорт у CSV'}
            </button>
            <Link className="btn btn--primary" to="/digitized-books/new">+ Додати оцифровану книгу</Link>
          </div>
        )}
      </div>
      {message && <div className="alert alert--success" role="status">{message}</div>}
      {error && <div className="alert alert--error" role="alert">{error}</div>}

      <BookFilters onChange={setQuery} optionsUrl="/api/v1/digitized-books/filter-options">
        <select className="input filters__select" aria-label="Сортування" value={sort}
                onChange={e => setSort(e.target.value)}>
          <option value="publishingYear,desc">Спочатку нові</option>
          <option value="publishingYear,asc">Спочатку старі</option>
          <option value="name,asc">За назвою</option>
        </select>
      </BookFilters>

      <div className="card">
        <table className="table">
          <thead>
          <tr>
            <th>Назва</th>
            <th>Автори</th>
            <th>Тип ресурсу</th>
            <th>Рік публікації</th>
            <th>Мова</th>
            <th>Авторське право</th>
            {canEdit && <th className="table__actions">Дії</th>}
          </tr>
          </thead>
          <tbody>
          {books?.map(book => (
            <tr key={book.id} className="table__row-link">
              <td>
                <div className="book-cell">
                  <BookCover id={book.id} name={book.name} authors={book.authors} coverUrl={book.coverUrl} />
                  <Link className="table__primary table__link" to={`/digitized-books/${book.id}`}>{book.name}</Link>
                </div>
              </td>
              <td>{book.authors.join(', ')}</td>
              <td><TypeBadge type={book.resourceType} /></td>
              <td>{book.publishingYear}</td>
              <td>{book.language}</td>
              <td><CopyrightBadge copyrighted={book.isCopyrighted} /></td>
              {canEdit && (
                <td className="table__actions">
                  <Link className="icon-btn" to={`/digitized-books/${book.id}/edit`}
                        aria-label={`Редагувати «${book.name}»`}>✎</Link>
                  {canDelete && <button className="icon-btn icon-btn--danger" type="button" onClick={() => handleDelete(book)}
                                        aria-label={`Видалити «${book.name}»`}>🗑</button>}
                </td>
              )}
            </tr>
          ))}
          {!data && (
            <tr className="table__empty">
              <td colSpan={canEdit ? 7 : 6}>Завантаження…</td>
            </tr>
          )}
          {books?.length === 0 && (
            <tr className="table__empty">
              <td colSpan={canEdit ? 7 : 6}>Книги відсутні</td>
            </tr>
          )}
          </tbody>
        </table>
      </div>
      {data && <Pagination page={data.page} onChange={setPage} />}
    </Layout>
  )
}

export function TypeBadge({ type }: { type: string }) {
  return <span className={'badge ' + (type === 'Стародрук' ? 'badge--old' : 'badge--primary')}>{type}</span>
}

export function CopyrightBadge({ copyrighted }: { copyrighted: boolean }) {
  return <span className={'badge ' + (copyrighted ? 'badge--danger' : 'badge--muted')}>{copyrighted ? 'Так' : 'Ні'}</span>
}