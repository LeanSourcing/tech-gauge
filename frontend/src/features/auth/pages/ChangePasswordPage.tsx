import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { errorMessage, fieldErrors } from '../../../shared/api/problem'
import { FormField } from '../../../shared/components/FormField'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import { useNavigationNotice } from '../../../shared/hooks/useNavigationNotice'
import { PASSWORD_MAX_LENGTH, PASSWORD_MIN_LENGTH } from '../types'
import { useAuth } from '../useAuth'
import styles from './AuthPage.module.css'

const FIELDS = ['currentPassword', 'newPassword'] as const

/** Also shown, and the only page available, while the user must replace a temporary password. */
export function ChangePasswordPage() {
  const { state, changePassword } = useAuth()
  const navigate = useNavigate()
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [changed, setChanged] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [notice] = useNavigationNotice()
  const forced = state.status === 'authenticated' && state.user.mustChangePassword

  function validate(): Record<string, string> {
    const found: Record<string, string> = {}
    if (!currentPassword) {
      found.currentPassword = 'Enter your current password.'
    }
    if (newPassword.length < PASSWORD_MIN_LENGTH || newPassword.length > PASSWORD_MAX_LENGTH) {
      found.newPassword = `Use ${PASSWORD_MIN_LENGTH} to ${PASSWORD_MAX_LENGTH} characters.`
    }
    if (confirmation !== newPassword) {
      found.confirmation = 'The passwords do not match.'
    }
    return found
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const found = validate()
    setErrors(found)
    setFormError(null)
    setChanged(false)
    if (Object.keys(found).length > 0) {
      return
    }
    setSubmitting(true)
    try {
      await changePassword(currentPassword, newPassword)
      setCurrentPassword('')
      setNewPassword('')
      setConfirmation('')
      if (forced) {
        navigate('/', { replace: true })
      } else {
        setChanged(true)
      }
    } catch (error) {
      const { byField, other } = fieldErrors(error, FIELDS)
      setErrors(byField)
      setFormError(other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error)))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className={styles.card}>
      <h1 tabIndex={-1}>Change password</h1>
      <LiveStatus message={notice} className={styles.status} />
      {forced && <p>Your password was set by an administrator. Choose a new password to continue.</p>}
      {changed && (
        <p role="status" className={styles.success}>
          Your password has been changed. You have been logged out everywhere else.
        </p>
      )}
      <form noValidate onSubmit={handleSubmit}>
        {formError && <p role="alert">{formError}</p>}
        <FormField
          label="Current password"
          type="password"
          name="currentPassword"
          autoComplete="current-password"
          value={currentPassword}
          onChange={(event) => setCurrentPassword(event.target.value)}
          error={errors.currentPassword}
        />
        <FormField
          label="New password"
          type="password"
          name="newPassword"
          autoComplete="new-password"
          hint={`${PASSWORD_MIN_LENGTH} to ${PASSWORD_MAX_LENGTH} characters, different from your email address and your current password.`}
          value={newPassword}
          onChange={(event) => setNewPassword(event.target.value)}
          error={errors.newPassword}
        />
        <FormField
          label="Repeat the new password"
          type="password"
          name="confirmation"
          autoComplete="new-password"
          value={confirmation}
          onChange={(event) => setConfirmation(event.target.value)}
          error={errors.confirmation}
        />
        <button type="submit" disabled={submitting}>
          {submitting ? 'Changing…' : 'Change password'}
        </button>
      </form>
    </div>
  )
}
