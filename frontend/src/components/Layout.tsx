import { startTransition, useEffect, useState, type ReactNode } from 'react'
import { LOAD_ERROR_EVENT } from '../api'
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { REDIRECT_KEY } from '../auth/guards'
import Brand from './Brand'

const navClass = ({ isActive }: { isActive: boolean }) => 'nav__link' + (isActive ? ' nav__link--active' : '')

export default function Layout({ children, narrow = false }: { children: ReactNode; narrow?: boolean }) {
  const { user, logout, hasAnyRole } = useAuth()
  const navigate = useNavigate()

  const location = useLocation()

  const [loadFailed, setLoadFailed] = useState(false)
  useEffect(() => {
    const show = () => setLoadFailed(true)
    window.addEventListener(LOAD_ERROR_EVENT, show)
    return () => window.removeEventListener(LOAD_ERROR_EVENT, show)
  }, [])
  useEffect(() => setLoadFailed(false), [location.pathname])

  const handleLogout = () => {
    // the router navigates in a transition; logging out in the same one commits both together, otherwise
    // RequireAuth re-renders the current page without a user and saves it as the next user's redirect
    startTransition(() => {
      navigate('/digitized-books')
      logout()
    })
  }

  // come back to the page the visitor was browsing after login
  const rememberPage = () => sessionStorage.setItem(REDIRECT_KEY, location.pathname + location.search)

  return (
    <div className="app">
      <aside className="sidebar">
        <Brand />

        {!hasAnyRole('DIGITAL_ARCHIVE_DEPARTMENT', 'BOOK_DELIVERY_DEPARTMENT', 'ADMIN') ? (
          <nav className="nav">
            <NavLink className={navClass} to="/digitized-books">Каталог</NavLink>
            {user && <NavLink className={navClass} to="/physical-books">Фізичні книги</NavLink>}
            {hasAnyRole('READER') && <NavLink className={navClass} to="/book-orders">Мої замовлення</NavLink>}
            {user && <NavLink className={navClass} to="/profile">Профіль</NavLink>}
          </nav>
        ) : (
          <nav className="nav">
            <NavLink className={navClass} to="/digitized-books">Оцифровані книги</NavLink>
            <NavLink className={navClass} to="/physical-books">Фізичні книги</NavLink>
            {hasAnyRole('BOOK_DELIVERY_DEPARTMENT', 'ADMIN') &&
              <NavLink className={navClass} to="/book-orders">Замовлення</NavLink>}
            <NavLink className={navClass} to="/cover-analyses">Аналізи обкладинок</NavLink>
            {hasAnyRole('ADMIN') && <NavLink className={navClass} to="/users">Користувачі</NavLink>}
            {hasAnyRole('ADMIN') && <NavLink className={navClass} to="/library-cards">Картки читачів</NavLink>}
            <NavLink className={navClass} to="/profile">Профіль</NavLink>
          </nav>
        )}

        {user ? (
          <div className="sidebar__user">
            <div>
              <div className="sidebar__user-name">{user.name}</div>
              <div className="sidebar__user-role">{user.username}</div>
            </div>
            <button className="icon-btn" type="button" onClick={handleLogout}>Вийти</button>
          </div>
        ) : (
          <div className="sidebar__user">
            <Link className="btn btn--primary btn--block" to="/login" onClick={rememberPage}>Увійти</Link>
          </div>
        )}
      </aside>

      <main className={narrow ? 'content content--narrow' : 'content'}>
        {loadFailed && <div className="alert alert--error" role="alert">
          Не вдалося завантажити дані. Спробуйте оновити сторінку.
        </div>}
        {children}
      </main>
    </div>
  )
}