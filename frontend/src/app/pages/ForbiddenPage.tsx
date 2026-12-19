import { Link } from 'react-router'

export function ForbiddenPage() {
  return (
    <>
      <h1 tabIndex={-1}>No access</h1>
      <p>Your roles do not give you access to this page.</p>
      <p>
        <Link to="/">Go to the home page</Link>
      </p>
    </>
  )
}
