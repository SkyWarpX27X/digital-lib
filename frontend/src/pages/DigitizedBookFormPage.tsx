import { useEffect, useState, type ChangeEvent, type DragEvent, type FormEvent } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { api, ApiError, reportLoadError } from '../api'
import AnalyzeCoverButton from '../components/AnalyzeCoverButton'
import BookSearchSelect from '../components/BookSearchSelect'
import Layout from '../components/Layout'
import { fillEmpty, type BookMetadataSuggestion } from '../coverAnalyses'
import { LANGUAGES, RESOURCE_TYPES, type DigitizedBook, type DigitizedBookRequest } from '../digitizedBooks'
import type { PhysicalBook } from '../physicalBooks'
import { useTitle } from '../useTitle'

type Field = 'physicalBookId' | 'name' | 'authors' | 'publishingYear' | 'language' | 'resourceType'
interface Form extends Record<Field, string> {
  description: string
  topic: string
  isCopyrighted: boolean
}
type Errors = Partial<Record<Field | 'pdf', string>>

const EMPTY_FORM: Form = {
  physicalBookId: '', name: '', authors: '', publishingYear: '', language: '', resourceType: '',
  description: '', topic: '', isCopyrighted: false,
}

function splitAuthors(authors: string) {
  return authors.split(',').map(author => author.trim()).filter(author => author !== '')
}

function fromPhysical(book: PhysicalBook): Partial<Form> {
  return {
    physicalBookId: book.id, name: book.name, authors: book.authors.join(', '),
    publishingYear: book.publishingYear, language: book.language, resourceType: book.resourceType,
    description: book.description, topic: book.topic,
  }
}

function validate(form: Form, pdf: File | null, creating: boolean): Errors {
  const errors: Errors = {}
  if (creating && !form.physicalBookId) errors.physicalBookId = 'Виберіть книгу зі списку'
  if (form.name.trim() === '') errors.name = 'Назва має бути вказана'
  if (splitAuthors(form.authors).length === 0) errors.authors = 'Автори мають бути вказані'

  const year = form.publishingYear.trim()
  if (year === '') errors.publishingYear = 'Рік має бути вказаний'
  else if (!/^\d{1,4}$/.test(year)) errors.publishingYear = 'Рік має бути числом'
  else if (Number(year) > new Date().getFullYear()) errors.publishingYear = 'Рік публікації не може бути у майбутньому'

  if (!form.language) errors.language = 'Мова має бути вказана'
  if (!form.resourceType) errors.resourceType = 'Тип ресурсу має бути вказаний'
  else if (!errors.publishingYear && form.resourceType === 'Книга' && Number(year) <= 1830)
    errors.resourceType = 'Книги видані раніше за 1830 можуть бути лише стародруками'
  else if (!errors.publishingYear && form.resourceType === 'Стародрук' && Number(year) > 1830)
    errors.resourceType = 'Книги видані пізніше за 1830 не можуть бути стародруками'
  if (creating && !pdf) errors.pdf = 'Оберіть PDF-файл книги'
  return errors
}

export default function DigitizedBookFormPage() {
  const { id } = useParams()
  const creating = id === undefined
  useTitle(creating ? 'Додати оцифровану книгу' : 'Редагувати оцифровану книгу')
  const navigate = useNavigate()
  // set when coming from an order on /book-orders
  const preselected = useSearchParams()[0].get('physicalBookId')
  const [form, setForm] = useState<Form>(EMPTY_FORM)
  const [errors, setErrors] = useState<Errors>({})
  const [physicalBook, setPhysicalBook] = useState<PhysicalBook | null>(null)
  const [formError, setFormError] = useState<string>()
  const [pdf, setPdf] = useState<File | null>(null)
  const [cover, setCover] = useState<File | null>(null)
  const [coverPreview, setCoverPreview] = useState<string | null>(null)
  // fields filled from the cover analysis, marked until the first edit
  const [aiFields, setAiFields] = useState<Set<string>>(new Set())
  // physical-book fields are read-only on creation until the user unlocks them
  const [unlocked, setUnlocked] = useState(false)
  const locked = creating && !unlocked

  useEffect(() => {
    if (!cover) return
    const url = URL.createObjectURL(cover)
    setCoverPreview(url)
    return () => URL.revokeObjectURL(url)
  }, [cover])

  useEffect(() => {
    if (creating) {
      if (!preselected) return
      api<PhysicalBook>(`/api/v1/physical-books/${preselected}`).then(book => {
        setPhysicalBook(book)
        setForm(current => ({ ...current, ...fromPhysical(book) }))
      }).catch(reportLoadError)
    } else {
      api<DigitizedBook>(`/api/v1/digitized-books/${id}`).then(({ coverUrl, pdfUrl: _, canRead: __, ...book }) => {
        setForm({ ...EMPTY_FORM, ...book, authors: book.authors.join(', ') })
        setCoverPreview(coverUrl)
      }).catch(reportLoadError)
    }
  }, [creating, id, preselected])

  const set = (patch: Partial<Form>) => {
    setForm(current => ({ ...current, ...patch }))
    setAiFields(current => new Set([...current].filter(field => !(field in patch))))
  }

  const applySuggestion = (suggestion: BookMetadataSuggestion) => {
    const { patch, filled } = fillEmpty(form, suggestion)
    // topic has no input on this form (it comes from the physical book), so don't change it unseen
    delete patch.topic
    setForm(current => ({ ...current, ...patch }))
    setAiFields(new Set(filled.filter(field => field !== 'topic')))
  }

  const choosePhysicalBook = (book: PhysicalBook | null) => {
    setPhysicalBook(book)
    set(book ? fromPhysical(book) : { physicalBookId: '' })
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    const validationErrors = validate(form, pdf, creating)
    setErrors(validationErrors)
    if (Object.keys(validationErrors).length > 0) return

    const request: DigitizedBookRequest = {
      name: form.name,
      authors: splitAuthors(form.authors),
      description: form.description,
      topic: form.topic,
      publishingYear: form.publishingYear.trim().padStart(4, '0'),
      language: form.language,
      resourceType: form.resourceType,
      isCopyrighted: form.isCopyrighted,
      physicalBookId: creating ? form.physicalBookId : undefined,
    }
    let body: BodyInit = JSON.stringify(request)
    if (creating) {
      const data = new FormData()
      data.append('data', new Blob([JSON.stringify(request)], { type: 'application/json' }))
      data.append('pdf', pdf!)
      if (cover) data.append('cover', cover)
      body = data
    }
    setFormError(undefined)
    try {
      // cover first: an invalid image (most likely failure) then leaves the book unchanged
      if (!creating && cover) {
        const data = new FormData()
        data.append('cover', cover)
        await api<DigitizedBook>(`/api/v1/digitized-books/${id}/cover`, { method: 'PUT', body: data })
      }
      await api<DigitizedBook>(creating ? '/api/v1/digitized-books' : `/api/v1/digitized-books/${id}`,
        { method: creating ? 'POST' : 'PUT', body })
      navigate('/digitized-books', { state: { message: creating ? 'Книгу успішно оцифровано' : 'Зміни збережено' } })
    } catch (e) {
      if (!(e instanceof ApiError)) throw e
      if (Object.keys(e.errors).length > 0) {
        setErrors(e.errors)
        const hidden = [e.errors.description, e.errors.topic].filter(Boolean)
        if (hidden.length > 0) setFormError(hidden.join(' '))
      }
      else setFormError(e.status === 413 ? 'Файл завеликий' : e.detail)
    }
  }

  const aiBadge = (field: Field) => aiFields.has(field) && <span className="badge badge--primary">AI</span>
  const inputClass = (field: Field) => 'input' + (errors[field] ? ' input--invalid' : '')
  const error = (field: Field) => errors[field] && <span className="field__error">{errors[field]}</span>
  const text = (field: Field, label: string) => (
    <div className="field">
      <label className="field__label" htmlFor={field}>{label} {aiBadge(field)}</label>
      <input id={field} name={field} className={inputClass(field)} value={form[field]} disabled={locked}
             inputMode={field === 'publishingYear' ? 'numeric' : undefined}
             onChange={(e: ChangeEvent<HTMLInputElement>) => set({ [field]: e.target.value })} />
      {error(field)}
    </div>
  )
  const select = (field: Field, label: string, options: string[]) => (
    <div className="field">
      <label className="field__label" htmlFor={field}>{label} {aiBadge(field)}</label>
      <select id={field} name={field} className={inputClass(field)} value={form[field]} disabled={locked}
              onChange={e => set({ [field]: e.target.value })}>
        <option value="">Оберіть…</option>
        {/* keep an existing value that isn't in the list selectable */}
        {[...new Set([...options, form[field]].filter(Boolean))].map(o => <option key={o} value={o}>{o}</option>)}
      </select>
      {error(field)}
    </div>
  )

  return (
    <Layout>
      <nav className="breadcrumbs" aria-label="Навігація">
        <Link to="/digitized-books">Оцифровані книги</Link> / <span>{creating ? 'Нова книга' : form.name}</span>
      </nav>
      <h1 className="page-title">{creating ? 'Додати оцифровану книгу' : 'Редагувати оцифровану книгу'}</h1>

      <form className="card form-card" onSubmit={handleSubmit} noValidate>
        <div className="form-card__body">
          {formError && <div className="alert alert--error" role="alert">{formError}</div>}

          {creating && (
            <div className="field">
              <label className="field__label" htmlFor="physicalBookId">Фізична книга</label>
              <BookSearchSelect id="physicalBookId" selected={physicalBook} onSelect={choosePhysicalBook}
                                invalid={!!errors.physicalBookId} />
              {error('physicalBookId')}
              <p className="field__hint">
                Введіть щонайменше 2 символи назви й виберіть книгу зі списку. Дані нижче підставляються з обраної книги.
              </p>
            </div>
          )}

          <h2 className="form-section">Дані книги</h2>
          {creating && (
            <>
              <div className="field">
                <label className="switch">
                  <input type="checkbox" checked={unlocked} onChange={e => setUnlocked(e.target.checked)} />
                  Змінити дані фізичної книги
                </label>
                <p className="field__hint">
                  Поля нижче заповнюються з обраної фізичної книги. Увімкніть, щоб редагувати їх або розпізнати з обкладинки.
                </p>
              </div>
              <AnalyzeCoverButton file={cover} disabled={locked} onSuggestion={applySuggestion} />
            </>
          )}
          {text('name', 'Назва')}
          <div className="field">
            <label className="field__label" htmlFor="authors">Автори {aiBadge('authors')}</label>
            <input id="authors" className={inputClass('authors')} value={form.authors} disabled={locked}
                   onChange={e => set({ authors: e.target.value })} />
            {error('authors')}
            <p className="field__hint">Якщо авторів кілька, перелічіть їх через кому.</p>
          </div>

          <div className="form-row">
            {text('publishingYear', 'Рік публікації')}
            {select('language', 'Мова', LANGUAGES)}
          </div>
          <div className="form-row">
            <div>
              {select('resourceType', 'Тип ресурсу', RESOURCE_TYPES)}
              <p className="field__hint field__hint--tight">
                «Книга» — видано після 1830 року, «Стародрук» — у 1830 році або раніше.
              </p>
            </div>
            <fieldset className="field radio-group">
              <legend className="field__label">Книга під авторськими правами?</legend>
              {[true, false].map(value => (
                <label key={String(value)} className={'radio' + (form.isCopyrighted === value ? ' radio--checked' : '')}>
                  <input type="radio" name="isCopyrighted" checked={form.isCopyrighted === value}
                         onChange={() => set({ isCopyrighted: value })} />
                  {value ? 'Так' : 'Ні'}
                </label>
              ))}
            </fieldset>
          </div>

          <div className="field">
            <span className="field__label">Обкладинка</span>
            <div className="cover-picker">
              {coverPreview
                ? <img className="cover-picker__preview" src={coverPreview} alt="Обкладинка" />
                : <div className="cover-picker__preview cover-picker__preview--empty" aria-hidden="true">🖼</div>}
              <div>
                <label className="btn btn--secondary">
                  {creating || !coverPreview ? 'Обрати зображення' : 'Замінити зображення'}
                  <input type="file" accept="image/jpeg,image/png" hidden
                         onChange={e => setCover(e.target.files?.[0] ?? null)} />
                </label>
                <p className="field__hint">
                  {creating ? "Необов'язково. " : 'Нова обкладинка замінить поточну після збереження. '}
                  JPG або PNG. Зображення іншої пропорції буде обрізано по центру до 2:3.
                </p>
              </div>
            </div>
          </div>

          {creating && (
            <div className="field">
              <span className="field__label">Файл книги</span>
              <label className={'dropzone' + (errors.pdf ? ' dropzone--invalid' : '')}
                     onDragOver={(e: DragEvent) => e.preventDefault()}
                     onDrop={(e: DragEvent) => { e.preventDefault(); setPdf(e.dataTransfer.files[0] ?? null) }}>
                <span className="dropzone__icon" aria-hidden="true">⇪</span>
                <strong>{pdf ? pdf.name : 'Перетягніть PDF-файл сюди'}</strong>
                <span className="field__hint">Підтримується лише формат PDF</span>
                <span className="btn btn--secondary">Обрати файл</span>
                <input type="file" accept="application/pdf" hidden onChange={e => setPdf(e.target.files?.[0] ?? null)} />
              </label>
              {errors.pdf && <span className="field__error">{errors.pdf}</span>}
            </div>
          )}
        </div>

        <div className="form-card__actions">
          <Link className="btn btn--secondary" to="/digitized-books">Скасувати</Link>
          <button className="btn btn--primary" type="submit">Зберегти</button>
        </div>

        {creating && (
          <div className="info-box">
            <strong>ⓘ Що станеться після збереження</strong>
            <ul>
              <li>Фізичну книгу буде видалено з каталогу фізичних книг.</li>
              <li>Відкрите замовлення на цю книгу, якщо воно є, буде автоматично закрите.</li>
            </ul>
          </div>
        )}
      </form>
    </Layout>
  )
}