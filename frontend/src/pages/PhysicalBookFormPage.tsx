import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, ApiError, reportLoadError } from '../api'
import AnalyzeCoverButton from '../components/AnalyzeCoverButton'
import Layout from '../components/Layout'
import { fillEmpty, type BookMetadataSuggestion } from '../coverAnalyses'
import type { PhysicalBook, PhysicalBookRequest } from '../physicalBooks'
import { useTitle } from '../useTitle'

type Field = 'name' | 'authors' | 'description' | 'topic' | 'publishingYear' | 'language' | 'resourceType'
type Form = Record<Field, string>
type Errors = Partial<Record<Field, string>>

const EMPTY_FORM: Form = {
  name: '', authors: '', description: '', topic: '', publishingYear: '', language: '', resourceType: '',
}

const DESCRIPTION_MAX = 500

function splitAuthors(authors: string) {
  return authors.split(',').map(author => author.trim()).filter(author => author !== '')
}

function validate(form: Form): Errors {
  const errors: Errors = {}
  const blank = (value: string) => value.trim() === ''

  if (blank(form.name)) errors.name = "Ім'я має бути вказане"
  else if (form.name.length > 100) errors.name = 'Назва не може бути довшою за 100 символів'
  if (splitAuthors(form.authors).length === 0) errors.authors = 'Автори мають бути вказані'
  if (blank(form.description)) errors.description = 'Опис має бути вказаний'
  else if (form.description.length > DESCRIPTION_MAX) errors.description = `Опис не може бути довшим за ${DESCRIPTION_MAX} символів`
  if (blank(form.topic)) errors.topic = 'Тема має бути вказана'
  else if (form.topic.length > 100) errors.topic = 'Тема не може бути довшою за 100 символів'

  const year = form.publishingYear.trim()
  if (year === '') errors.publishingYear = 'Рік має бути вказаний'
  else if (!/^\d{1,4}$/.test(year)) errors.publishingYear = 'Рік має бути числом'
  else if (Number(year) > new Date().getFullYear()) errors.publishingYear = 'Рік публікації не може бути у майбутньому'

  const language = form.language.trim()
  if (language === '') errors.language = 'Мова має бути вказана'
  else if (language.length < 3 || language.length > 30) errors.language = 'Довжина має бути від 3 до 30 символів'

  if (blank(form.resourceType)) errors.resourceType = 'Вид має бути вказано'
  return errors
}

export default function PhysicalBookFormPage() {
  const { id } = useParams()
  const creating = id === undefined
  const title = creating ? 'Додати фізичну книгу' : 'Редагувати фізичну книгу'
  useTitle(title)
  const navigate = useNavigate()
  const [form, setForm] = useState<Form>(EMPTY_FORM)

  useEffect(() => {
    if (creating) return
    api<PhysicalBook>(`/api/v1/physical-books/${id}`).then(book => {
      setForm({
        name: book.name, authors: book.authors.join(', '), description: book.description, topic: book.topic,
        publishingYear: book.publishingYear, language: book.language, resourceType: book.resourceType,
      })
    }).catch(reportLoadError)
  }, [creating, id])
  const [errors, setErrors] = useState<Errors>({})
  const [formError, setFormError] = useState<string>()
  // fields filled from the cover analysis, marked until the first edit
  const [aiFields, setAiFields] = useState<Set<Field>>(new Set())

  const applySuggestion = (suggestion: BookMetadataSuggestion) => {
    const { patch, filled } = fillEmpty(form, suggestion)
    setForm(current => ({ ...current, ...patch }))
    setAiFields(new Set(filled))
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    const validationErrors = validate(form)
    setErrors(validationErrors)
    if (Object.keys(validationErrors).length > 0) return

    const request: PhysicalBookRequest = {
      name: form.name,
      authors: splitAuthors(form.authors),
      description: form.description,
      topic: form.topic,
      publishingYear: form.publishingYear.trim().padStart(4, '0'),
      language: form.language,
      resourceType: form.resourceType,
    }
    setFormError(undefined)
    try {
      await api<PhysicalBook>(creating ? '/api/v1/physical-books' : `/api/v1/physical-books/${id}`,
        { method: creating ? 'POST' : 'PUT', body: JSON.stringify(request) })
      navigate('/physical-books', { state: { message: creating ? 'Книгу успішно додано' : 'Зміни збережено' } })
    } catch (e) {
      if (!(e instanceof ApiError)) throw e
      if (e.status === 422) setErrors({ resourceType: e.detail })
      else if (Object.keys(e.errors).length > 0) setErrors(e.errors)
      else setFormError(e.detail)
    }
  }

  const field = (id: Field, label: string, multiline = false) => {
    const props = {
      id,
      name: id,
      className: (multiline ? 'input input--textarea' : 'input') + (errors[id] ? ' input--invalid' : ''),
      value: form[id],
      onChange: (e: { target: { value: string } }) => {
        setForm({ ...form, [id]: e.target.value })
        setAiFields(current => new Set([...current].filter(field => field !== id)))
      },
    }
    return (
      <>
        <label className="field__label" htmlFor={id}>
          {label} {aiFields.has(id) && <span className="badge badge--primary">AI</span>}
        </label>
        {multiline
          ? <textarea {...props} rows={6} />
          : <input {...props} type="text" inputMode={id === 'publishingYear' ? 'numeric' : undefined} />}
        {errors[id] && <span className="field__error">{errors[id]}</span>}
      </>
    )
  }

  return (
    <Layout narrow>
      <h1 className="page-title">{title}</h1>

      <form className="card" onSubmit={handleSubmit} noValidate>
        <div className="form-card__body">
          {formError && <div className="alert alert--error" role="alert">{formError}</div>}
          {creating && <AnalyzeCoverButton onSuggestion={applySuggestion} />}
          {field('name', 'Назва')}
          {field('authors', 'Автори')}
          <p className="field__hint">Якщо авторів кілька, перелічіть їх через кому.</p>
          {field('description', 'Опис', true)}
          <p className="field__hint">{form.description.length}/{DESCRIPTION_MAX}</p>
          {field('topic', 'Тема')}
          {field('publishingYear', 'Рік публікації')}
          {field('language', 'Мова')}
          {field('resourceType', 'Вид')}
        </div>

        <div>
          <Link className="btn btn--secondary" to="/physical-books">Скасувати</Link>
          <button className="btn btn--primary" type="submit">Зберегти</button>
        </div>
      </form>
    </Layout>
  )
}