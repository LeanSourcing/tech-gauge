import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <>
      <h1 tabIndex={-1}>Page not found</h1>
      <p>This page does not exist.</p>
      <p>
        <Link to="/">Go to the home page</Link>
      </p>
    </>
  )
}
