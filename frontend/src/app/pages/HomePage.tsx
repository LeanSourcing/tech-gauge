import { Link } from 'react-router'
import { ROLE_LABELS } from '../../features/auth/types'
import { useAuth } from '../../features/auth/useAuth'
import { navigationFor } from '../navigation'

export function HomePage() {
  const { state } = useAuth()
  if (state.status !== 'authenticated') {
    return null
  }
  const { user } = state
  const areas = navigationFor(user.roles)
  return (
    <>
      <h1 tabIndex={-1}>Welcome, {user.firstName}</h1>
      <p>Your roles: {user.roles.map((role) => ROLE_LABELS[role]).join(', ')}</p>
      {areas.length > 0 && (
        <>
          <h2>Areas</h2>
          <ul>
            {areas.map((area) => (
              <li key={area.to}>
                <Link to={area.to}>{area.label}</Link>
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  )
}
