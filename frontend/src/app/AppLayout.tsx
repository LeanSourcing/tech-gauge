import { useEffect, useRef } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router'
import { useAuth } from '../features/auth/useAuth'
import styles from './AppLayout.module.css'
import { navigationFor } from './navigation'
import { CHANGE_PASSWORD_PATH } from './RequireAuth'

/** The page frame for logged-in users. After navigation, focus moves to the new page's heading. */
export function AppLayout() {
  const { state, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const main = useRef<HTMLElement>(null)
  const firstPage = useRef(true)

  useEffect(() => {
    if (firstPage.current) {
      firstPage.current = false
      return
    }
    main.current?.querySelector<HTMLElement>('h1')?.focus()
  }, [location.pathname])

  if (state.status !== 'authenticated') {
    return null
  }
  const { user } = state
  const items = user.mustChangePassword ? [] : navigationFor(user.roles)

  async function handleLogout() {
    await logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className={styles.shell}>
      <a href="#main" className="skip-link">
        Skip to main content
      </a>
      <header className={styles.sidebar}>
        <Link to="/" className={styles.brand}>
          <span className={styles.logo} aria-hidden="true">
            TG
          </span>
          TechGauge
        </Link>
        {items.length > 0 && (
          <nav aria-label="Main" className={styles.navigation}>
            <ul>
              {items.map((item) => (
                <li key={item.to}>
                  <NavLink to={item.to}>{item.label}</NavLink>
                </li>
              ))}
            </ul>
          </nav>
        )}
        <div className={styles.account}>
          <div className={styles.user}>
            <span className={styles.avatar} aria-hidden="true">
              {user.firstName.charAt(0)}
              {user.lastName.charAt(0)}
            </span>
            <span>
              {user.firstName} {user.lastName}
            </span>
          </div>
          {!user.mustChangePassword && <NavLink to={CHANGE_PASSWORD_PATH}>Change password</NavLink>}
          <button type="button" className={styles.logout} onClick={handleLogout}>
            Log out
          </button>
        </div>
      </header>
      <main id="main" ref={main} className={styles.main}>
        <Outlet />
      </main>
    </div>
  )
}
