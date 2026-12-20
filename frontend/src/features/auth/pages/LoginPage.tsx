import { useState, type FormEvent } from 'react'
import { Navigate, useLocation } from 'react-router'
import { errorMessage, fieldErrors } from '../../../shared/api/problem'
import { FormField } from '../../../shared/components/FormField'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import { LoadingState } from '../../../shared/components/LoadingState'
import { returnPath } from '../returnPath'
import type { EndReason } from '../session'
import { useAuth } from '../useAuth'
import styles from './AuthPage.module.css'

const FIELDS = ['email', 'password'] as const

const ENDED_MESSAGES: Record<EndReason, string> = {
  expired: 'Your login has ended. Log in again.',
  'expired-elsewhere': 'Your login has ended. Log in again.',
  'logged-out-elsewhere': 'You have been logged out in another tab.',
}

export function LoginPage() {
  const { state, login } = useAuth()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (state.status === 'loading') {
    return (
      <main className={styles.page}>
        <LoadingState label="Checking your login" />
      </main>
    )
  }
  if (state.status === 'authenticated') {
    return <Navigate to={returnPath(location.state)} replace />
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const missing: Record<string, string> = {}
    if (!email.trim()) {
      missing.email = 'Enter your email address.'
    }
    if (!password) {
      missing.password = 'Enter your password.'
    }
    setErrors(missing)
    setFormError(null)
    if (Object.keys(missing).length > 0) {
      return
    }
    setSubmitting(true)
    try {
      await login(email, password)
    } catch (error) {
      const { byField, other } = fieldErrors(error, FIELDS)
      setErrors(byField)
      setFormError(other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error)))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className={styles.page}>
      <div className={styles.card}>
        <h1>Log in to TechGauge</h1>
        <LiveStatus message={state.status === 'anonymous' && state.ended ? ENDED_MESSAGES[state.ended] : null} className={styles.status} />
        <form noValidate onSubmit={handleSubmit}>
          {formError && <p role="alert">{formError}</p>}
          <FormField
            label="Email"
            type="email"
            name="email"
            autoComplete="username"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            error={errors.email}
          />
          <FormField
            label="Password"
            type="password"
            name="password"
            autoComplete="current-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            error={errors.password}
          />
          <button type="submit" disabled={submitting}>
            {submitting ? 'Logging in…' : 'Log in'}
          </button>
        </form>
      </div>
    </main>
  )
}
