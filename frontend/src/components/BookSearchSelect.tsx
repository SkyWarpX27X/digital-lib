import { useEffect, useId, useState, type KeyboardEvent } from 'react'
import { api, type Page } from '../api'
import type { PhysicalBook } from '../physicalBooks'

const LIMIT = 10
const MIN_LENGTH = 2

function highlight(text: string, query: string) {
  const start = text.toLowerCase().indexOf(query.toLowerCase())
  if (start < 0 || !query) return text
  const end = start + query.length
  return <>{text.slice(0, start)}<mark>{text.slice(start, end)}</mark>{text.slice(end)}</>
}

/**
 * Picks a physical book by searching the catalog by name (the catalog is paged, so a full <select> can't list it).
 * Typing after a choice clears it: the value is the chosen book, never the typed text.
 */
export default function BookSearchSelect({ id, selected, onSelect, invalid, disabled }: {
  id: string
  selected: PhysicalBook | null
  onSelect: (book: PhysicalBook | null) => void
  invalid?: boolean
  disabled?: boolean
}) {
  const [text, setText] = useState(selected?.name ?? '')
  const [results, setResults] = useState<Page<PhysicalBook> | null>(null)
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)
  const listId = useId()

  // a book chosen outside (e.g. preselected from an order) shows its name
  useEffect(() => {
    if (selected) setText(selected.name)
  }, [selected])

  const query = text.trim()
  useEffect(() => {
    if (!open || query.length < MIN_LENGTH) {
      setResults(null)
      return
    }
    // a late answer for "ти" must not replace the one for "тигр"
    const controller = new AbortController()
    const timer = setTimeout(() => {
      const params = new URLSearchParams({ name: query, size: String(LIMIT) })
      api<Page<PhysicalBook>>(`/api/v1/physical-books?${params}`, { signal: controller.signal })
        .then(page => {
          setResults(page)
          setActive(-1)
        })
        .catch(e => {
          if (!(e instanceof DOMException && e.name === 'AbortError')) throw e
        })
    }, 300)
    return () => {
      clearTimeout(timer)
      controller.abort()
    }
  }, [query, open])

  const books = results?.content ?? []
  const expanded = open && results !== null

  const choose = (book: PhysicalBook) => {
    onSelect(book)
    setText(book.name)
    setOpen(false)
  }

  const handleKeyDown = (e: KeyboardEvent) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setOpen(true)
      setActive(i => Math.min(i + 1, books.length - 1))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setActive(i => Math.max(i - 1, 0))
    } else if (e.key === 'Enter' && expanded && active >= 0) {
      e.preventDefault()
      choose(books[active])
    } else if (e.key === 'Escape') {
      setOpen(false)
    }
  }

  const optionId = (index: number) => `${listId}-${index}`

  return (
    <div className="combobox">
      <input id={id} className={'input' + (invalid ? ' input--invalid' : '')} type="text" autoComplete="off"
             role="combobox" aria-autocomplete="list" aria-expanded={expanded} aria-controls={listId}
             aria-activedescendant={expanded && active >= 0 ? optionId(active) : undefined}
             placeholder="Почніть вводити назву книги…" value={text} disabled={disabled}
             onChange={e => {
               setText(e.target.value)
               setOpen(true)
               if (selected) onSelect(null)
             }}
             onFocus={() => setOpen(true)}
             onBlur={() => setOpen(false)}
             onKeyDown={handleKeyDown} />
      <div className="combobox__popup" hidden={!expanded}>
        <ul id={listId} role="listbox" className="combobox__list" aria-label="Знайдені книги">
          {books.map((book, index) => (
            <li key={book.id} id={optionId(index)} role="option" aria-selected={index === active}
                className="combobox__option"
                // mousedown, not click: keeps focus in the input so blur doesn't close the list first
                onMouseDown={e => {
                  e.preventDefault()
                  choose(book)
                }}
                onMouseEnter={() => setActive(index)}>
              <span className="combobox__name">{highlight(book.name, query)}</span>
              <span className="combobox__meta">{book.authors.join(', ')}, {book.publishingYear}</span>
            </li>
          ))}
        </ul>
        {results && books.length === 0 && <p className="combobox__note">Нічого не знайдено</p>}
        {results && results.page.totalElements > LIMIT && (
          <p className="combobox__note">Показано {LIMIT} з {results.page.totalElements}. Уточніть назву.</p>
        )}
      </div>
    </div>
  )
}
