import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { api, ApiError } from '../api'
import { ROLE_LABELS, useAuth, type Role } from '../auth/AuthContext'
import Layout from '../components/Layout'
import Pagination, { useDebounced, usePage, usePageData } from '../components/Pagination'
import { useTitle } from '../useTitle'

interface User {
  id: string
  username: string
  name: string
  surname: string
  patronymic?: string | null
  role: Role
  isActive: boolean
}

export const ROLES = Object.keys(ROLE_LABELS) as Role[]

export function fullName(person: { surname: string; name: string; patronymic?: string | null }) {
  return [person.surname, person.name, person.patronymic].filter(Boolean).join(' ')
}

export default function UsersPage() {
  useTitle('Користувачі')
  const { user: me } = useAuth()
  const location = useLocation()
  const [message, setMessage] = useState<string | undefined>(location.state?.message)
  const [error, setError] = useState<string>()
  const [query, setQuery] = useState('')
  const [role, setRole] = useState('')
  const filters = new URLSearchParams()
  const q = useDebounced(query.trim())
  if (q) filters.set('q', q)
  if (role) filters.set('role', role)
  const [page, setPage] = usePage(filters.toString())
  filters.set('page', String(page))
  const [data, setData] = usePageData<User>(`/api/v1/users?${filters}`)
  const users = data?.content

  const update = async (target: User, change: { role?: Role; isActive?: boolean }, success: string) => {
    try {
      const updated = await api<User>(`/api/v1/users/${target.id}`, { method: 'PATCH', body: JSON.stringify(change) })
      setData(current => current && { ...current, content: current.content.map(u => u.id === updated.id ? updated : u) })
      setMessage(success)
      setError(undefined)
    } catch (e) {
      if (!(e instanceof ApiError)) throw e
      setError(e.detail)
      setMessage(undefined)
    }
  }

  return (
    <Layout>
      <div className="page-header">
        <div>
          <h1 className="page-title">Користувачі</h1>
          {data && <p className="page-subtitle">Усього: {data.page.totalElements}</p>}
        </div>
        <Link className="btn btn--primary" to="/users/new">+ Новий користувач</Link>
      </div>
      {message && <div className="alert alert--success" role="status">{message}</div>}
      {error && <div className="alert alert--error" role="alert">{error}</div>}

      <div className="filters">
        <input className="input filters__search" type="search" placeholder="ПІБ або логін"
               aria-label="Пошук за ПІБ або логіном" value={query} onChange={e => setQuery(e.target.value)} />
        <select className="input filters__select" aria-label="Роль" value={role} onChange={e => setRole(e.target.value)}>
          <option value="">Роль: усі</option>
          {ROLES.map(r => <option key={r} value={r}>{ROLE_LABELS[r]}</option>)}
        </select>
      </div>

      <div className="card">
        <table className="table">
          <thead>
          <tr>
            <th>ПІБ</th>
            <th>Логін</th>
            <th>Роль</th>
            <th>Статус</th>
            <th className="table__actions">Дії</th>
          </tr>
          </thead>
          <tbody>
          {users?.map(u => {
            // the admin can't demote or deactivate themselves
            const self = u.id === me?.id
            return (
              <tr key={u.id}>
                <td className="table__primary">{fullName(u)}</td>
                <td>{u.username}</td>
                <td>
                  <select className="input" aria-label={`Роль користувача ${u.username}`} value={u.role} disabled={self}
                          onChange={e => update(u, { role: e.target.value as Role }, 'Роль змінено')}>
                    {ROLES.map(r => <option key={r} value={r}>{ROLE_LABELS[r]}</option>)}
                  </select>
                </td>
                <td>
                  <span className={'badge ' + (u.isActive ? 'badge--primary' : 'badge--muted')}>
                    {u.isActive ? 'Активний' : 'Деактивований'}
                  </span>
                </td>
                <td className="table__actions">
                  <button className="btn btn--secondary" type="button" disabled={self}
                          onClick={() => update(u, { isActive: !u.isActive },
                            u.isActive ? 'Обліковий запис деактивовано' : 'Обліковий запис активовано')}>
                    {u.isActive ? 'Деактивувати' : 'Активувати'}
                  </button>
                </td>
              </tr>
            )
          })}
          {users?.length === 0 && (
            <tr className="table__empty">
              <td colSpan={5}>Користувачів не знайдено</td>
            </tr>
          )}
          </tbody>
        </table>
      </div>
      {data && <Pagination page={data.page} onChange={setPage} />}
    </Layout>
  )
}
