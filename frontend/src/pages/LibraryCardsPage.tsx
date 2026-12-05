import { useState } from 'react'
import Layout from '../components/Layout'
import Pagination, { useDebounced, usePage, usePageData } from '../components/Pagination'
import { useTitle } from '../useTitle'
import { fullName } from './UsersPage'

interface LibraryCardOverview {
  ownerId: string
  surname: string
  name: string
  patronymic?: string | null
  email: string
  birthYear: string
  livingAddress: string
  workOrStudyAddress?: string | null
}

export default function LibraryCardsPage() {
  useTitle('Картки читачів')
  const [query, setQuery] = useState('')
  const q = useDebounced(query.trim())
  const filters = new URLSearchParams(q ? { q } : {})
  const [page, setPage] = usePage(filters.toString())
  filters.set('page', String(page))
  const [data] = usePageData<LibraryCardOverview>(`/api/v1/library-cards?${filters}`)
  const cards = data?.content

  return (
    <Layout>
      <div className="page-header">
        <div>
          <h1 className="page-title">Картки читачів</h1>
          {data && <p className="page-subtitle">Усього: {data.page.totalElements}</p>}
        </div>
      </div>

      <div className="filters">
        <input className="input filters__search" type="search" placeholder="ПІБ або пошта"
               aria-label="Пошук за ПІБ або поштою" value={query} onChange={e => setQuery(e.target.value)} />
      </div>

      <div className="card">
        <table className="table">
          <thead>
          <tr>
            <th>ПІБ</th>
            <th>Електронна пошта</th>
            <th>Рік народження</th>
            <th>Адреса проживання</th>
            <th>Адреса роботи або навчання</th>
          </tr>
          </thead>
          <tbody>
          {cards?.map(card => (
            <tr key={card.ownerId}>
              <td className="table__primary">{fullName(card)}</td>
              <td>{card.email}</td>
              <td>{card.birthYear}</td>
              <td>{card.livingAddress}</td>
              <td>{card.workOrStudyAddress ?? '—'}</td>
            </tr>
          ))}
          {cards?.length === 0 && (
            <tr className="table__empty">
              <td colSpan={5}>Картки відсутні</td>
            </tr>
          )}
          </tbody>
        </table>
      </div>
      {data && <Pagination page={data.page} onChange={setPage} />}
    </Layout>
  )
}
