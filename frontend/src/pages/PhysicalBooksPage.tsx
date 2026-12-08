import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import BookFilters from '../components/BookFilters'
import Layout from '../components/Layout'
import Pagination, { usePage, usePageData } from '../components/Pagination'
import type { PhysicalBook } from '../physicalBooks'
import { EDITOR_ROLES } from './DigitizedBooksPage'
import { useTitle } from '../useTitle'

export default function PhysicalBooksPage() {
  useTitle('Фізичні книги')
  const { hasAnyRole } = useAuth()
  const location = useLocation()
  const message: string | undefined = location.state?.message
  const [query, setQuery] = useState('')
  const [page, setPage] = usePage(query)
  const [data] = usePageData<PhysicalBook>(`/api/v1/physical-books?${query}${query ? '&' : ''}page=${page}`)
  const books = data?.content

  return (
    <Layout>
      <div className="page-header">
        <div>
          <h1 className="page-title">Фізичні книги</h1>
        </div>
        <div className="filters">
          {hasAnyRole(...EDITOR_ROLES) &&
            <Link className="btn btn--secondary" to="/physical-books/import">Імпорт з CSV</Link>}
          {hasAnyRole(...EDITOR_ROLES) &&
            <Link className="btn btn--primary" to="/physical-books/new">Додати фізичну книгу</Link>}
        </div>
      </div>
      {message && <div className="alert alert--success" role="status">{message}</div>}
      <BookFilters onChange={setQuery} optionsUrl="/api/v1/physical-books/filter-options" />
      <div className="card">
        <table className="table">
          <thead>
          <tr>
            <th>Назва</th>
            <th>Автори</th>
            <th>Тема</th>
            <th>Рік публікації</th>
            <th>Мова</th>
            <th>Вид</th>
          </tr>
          </thead>
          <tbody>
          {books?.map(book => (
            <tr key={book.id}>
              <td>
                <div className="table__primary">{book.name}</div>
                {book.description && <div className="field__hint">{book.description}</div>}
              </td>
              <td>{book.authors.join(', ')}</td>
              <td>{book.topic}</td>
              <td>{book.publishingYear}</td>
              <td>{book.language}</td>
              <td>{book.resourceType}</td>
            </tr>
          ))}
          {!data && (
            <tr className="table__empty">
              <td colSpan={6}>Завантаження…</td>
            </tr>
          )}
          {books?.length === 0 && (
            <tr className="table__empty">
              <td colSpan={6}>Книги відсутні</td>
            </tr>
          )}
          </tbody>
        </table>
      </div>
      {data && <Pagination page={data.page} onChange={setPage} />}
    </Layout>
  )
}