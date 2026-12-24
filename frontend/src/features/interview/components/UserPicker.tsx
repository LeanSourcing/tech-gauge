import { ErrorState } from '../../../shared/components/ErrorState'
import { CheckboxGroupField } from '../../../shared/components/FormField'
import { LoadingState } from '../../../shared/components/LoadingState'
import type { AsyncResult } from '../../../shared/hooks/useAsync'
import { fullName, type Interviewer, type InterviewerOption } from '../types'

export interface UserPickerProps {
  /** The users who can be assigned now. */
  options: AsyncResult<InterviewerOption[]>
  /** The users assigned now: those no longer available stay listed until they are removed and saved. */
  assigned?: readonly Interviewer[]
  selected: readonly string[]
  onChange: (selected: string[]) => void
  error?: string
  label: string
  /** The field's name, as the backend names it, such as `interviewerIds`. */
  name: string
  hint: string
  /** For the loading state, such as "the interviewers". */
  loadingSubject: string
  /** Shown instead of the checkboxes when nobody can be chosen. */
  noUsersMessage: string
}

/**
 * Users as checkboxes, with the assigned ones who are no longer available marked: for the interviewers and the
 * hiring managers of an interview. Those can be removed but, once saved without them, not added again: the backend
 * refuses new users who are not available.
 */
export function UserPicker({ options, assigned = [], selected, onChange, error, label, name, hint, loadingSubject, noUsersMessage }: UserPickerProps) {
  if (options.status === 'error') {
    return <ErrorState error={options.error} onRetry={options.reload} />
  }
  if (!options.data) {
    return <LoadingState label={`Loading ${loadingSubject}`} />
  }
  const available = new Set(options.data.map((option) => option.id))
  const unavailable = assigned.filter((user) => !available.has(user.id))
  const choices = [
    ...unavailable.map((user) => ({
      value: String(user.id),
      label: `${fullName(user)} (${user.email}), no longer available`,
    })),
    ...options.data.map((option) => ({ value: String(option.id), label: `${fullName(option)} (${option.email})` })),
  ]
  return choices.length === 0 ? (
    <p>{noUsersMessage}</p>
  ) : (
    <CheckboxGroupField label={label} name={name} hint={hint} options={choices} selected={selected} onChange={onChange} error={error} />
  )
}
