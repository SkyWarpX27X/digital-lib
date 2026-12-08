import { useEffect, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { api, ApiError, reportLoadError } from '../api'
import { useAuth } from '../auth/AuthContext'
import { REDIRECT_KEY } from '../auth/guards'
import BookCover from '../components/BookCover'
import Layout from '../components/Layout'
import PdfViewer from '../components/PdfViewer'
import type { Bookmark, DigitizedBook } from '../digitizedBooks'
import { useTitle } from '../useTitle'
import NotFoundPage from './NotFoundPage'
import { TypeBadge } from './DigitizedBooksPage'

export default function DigitizedBookPage() {
  const { id } = useParams()
  const [book, setBook] = useState<DigitizedBook | null>(null)
  const [loadError, setLoadError] = useState<ApiError>()
  const { user, hasAnyRole } = useAuth()
  const reader = hasAnyRole('READER')
  const readerRef = useRef<HTMLDivElement>(null)
  const initialPage = Number(useSearchParams()[0].get('page')) || 1
  const [isFavorite, setIsFavorite] = useState(false)
  // null = no bookmark for this book yet
  const [bookmarkPage, setBookmarkPage] = useState<number | null>(null)
  const [message, setMessage] = useState<string>()
  const [error, setError] = useState<string>()
  useTitle(book?.name ?? 'Оцифрована книга')

  useEffect(() => {
    api<DigitizedBook>(`/api/v1/digitized-books/${id}`).then(setBook, e => {
      if (!(e instanceof ApiError)) throw e
      setLoadError(e)
    })
  }, [id])

  const bookmarkUrl = `/api/v1/bookmark/${user?.id}/${id}`
  useEffect(() => {
    if (!reader) return
    api<DigitizedBook[]>('/api/v1/favorites').then(list => setIsFavorite(list.some(b => b.id === id))).catch(reportLoadError)
    api<Bookmark>(bookmarkUrl).then(b => setBookmarkPage(b.pageNumber), e => {
      if (e instanceof ApiError && e.status === 404) setBookmarkPage(null)
      else reportLoadError(e)
    })
  }, [reader, id, bookmarkUrl])

  // shows the outcome of a favorite/bookmark action instead of failing silently
  const run = async (action: () => Promise<string | undefined>) => {
    try {
      const done = await action()
      setError(undefined)
      if (done) setMessage(done)
    } catch (e) {
      if (!(e instanceof ApiError)) throw e
      setMessage(undefined)
      setError(e.detail)
    }
  }

  const toggleFavorite = () => run(async () => {
    await api(`/api/v1/favorites/${id}`, { method: isFavorite ? 'DELETE' : 'PUT' })
    setIsFavorite(!isFavorite)
    return undefined
  })

  const saveBookmark = (pageNumber: number) => run(async () => {
    if (bookmarkPage === pageNumber) return `Закладка вже стоїть на сторінці ${pageNumber}`
    if (bookmarkPage !== null && !window.confirm(
      `У вас уже є закладка в цій книзі на сторінці ${bookmarkPage}. Нова закладка на сторінці ${pageNumber} замінить її. Продовжити?`))
      return undefined
    if (bookmarkPage === null)
      await api('/api/v1/bookmark', { method: 'POST', body: JSON.stringify({ bookId: id, pageNumber }) })
    else
      await api(bookmarkUrl, { method: 'PATCH', body: JSON.stringify({ pageNumber }) })
    setBookmarkPage(pageNumber)
    return `Закладку збережено на сторінці ${pageNumber}`
  })

  const removeBookmark = () => run(async () => {
    if (!window.confirm(`Видалити закладку на сторінці ${bookmarkPage}?`)) return undefined
    await api(bookmarkUrl, { method: 'DELETE' })
    setBookmarkPage(null)
    return 'Закладку видалено'
  })

  if (loadError?.status === 404) return <NotFoundPage />
  if (loadError) return <Layout><div className="alert alert--error" role="alert">
    {loadError.status === 400 ? 'Некоректне посилання на книгу.' : 'Не вдалося завантажити книгу. Спробуйте пізніше.'}
  </div></Layout>
  if (!book) return <Layout><p className="page-subtitle">Завантаження…</p></Layout>

  return (
    <Layout>
      <nav className="breadcrumbs" aria-label="Навігація">
        <Link to="/digitized-books">Оцифровані книги</Link> / <span>{book.name}</span>
      </nav>

      <div className="book-hero">
        <BookCover id={book.id} name={book.name} authors={book.authors} coverUrl={book.coverUrl} large />
        <div>
          <div className="book-hero__badges">
            <TypeBadge type={book.resourceType} />
            {!book.isCopyrighted && <span className="badge badge--muted">Вільний доступ</span>}
          </div>
          <h1 className="page-title">{book.name}</h1>
          <p className="book-hero__authors">{book.authors.join(', ')}</p>
          {book.description && <p>{book.description}</p>}

          <dl className="card details">
            <div><dt>Рік публікації</dt><dd>{book.publishingYear}</dd></div>
            <div><dt>Мова</dt><dd>{book.language}</dd></div>
            <div><dt>Тема</dt><dd>{book.topic || '—'}</dd></div>
            <div><dt>Тип ресурсу</dt><dd>{book.resourceType}</dd></div>
            <div><dt>Авторське право</dt><dd>{book.isCopyrighted ? 'Так' : 'Ні'}</dd></div>
          </dl>

          <div className="book-hero__actions">
            {book.pdfUrl && (
              <button className="btn btn--primary" type="button"
                      onClick={() => readerRef.current?.scrollIntoView({ behavior: 'smooth' })}>Читати</button>
            )}
            {reader && (
              <button className="btn btn--secondary" type="button" aria-pressed={isFavorite} onClick={toggleFavorite}>
                {isFavorite ? '♥ В улюбленому' : '♡ Додати в улюблене'}
              </button>
            )}
          </div>
        </div>
      </div>

      <div ref={readerRef}>
        {message && <div className="alert alert--success" role="status">{message}</div>}
        {error && <div className="alert alert--error" role="alert">{error}</div>}
        {book.pdfUrl
          ? <PdfViewer url={book.pdfUrl} fileName={book.name} initialPage={initialPage}
                       bookmarkPage={reader ? bookmarkPage : undefined}
                       onSaveBookmark={reader ? saveBookmark : undefined}
                       onRemoveBookmark={reader ? removeBookmark : undefined} />
          : !user
            ? <div className="alert alert--info">
                Книга захищена авторським правом. <Link to="/login"
                  onClick={() => sessionStorage.setItem(REDIRECT_KEY, `/digitized-books/${id}`)}>Увійдіть, щоб читати</Link>.
              </div>
            : hasAnyRole('READER') && (
              <div className="alert alert--info">
                Книга захищена авторським правом і доступна лише читачам із читацьким квитком.{' '}
                <Link to="/profile">Оформіть читацький квиток</Link>.
              </div>
            )}
      </div>
    </Layout>
  )
}