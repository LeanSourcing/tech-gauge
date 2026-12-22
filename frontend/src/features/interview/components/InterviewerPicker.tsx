import { ErrorState } from '../../../shared/components/ErrorState'
import { CheckboxGroupField } from '../../../shared/components/FormField'
import { LoadingState } from '../../../shared/components/LoadingState'
import type { AsyncResult } from '../../../shared/hooks/useAsync'
import { fullName, MAX_INTERVIEWERS, type Interviewer, type InterviewerOption } from '../types'

interface InterviewerPickerProps {
  options: AsyncResult<InterviewerOption[]>
  /** The interviewers assigned now: those no longer available stay listed until they are removed and saved. */
  assigned?: readonly Interviewer[]
  selected: readonly string[]
  onChange: (selected: string[]) => void
  error?: string
  /** A scheduled interview keeps at least one interviewer. */
  required: boolean
}

/**
 * The available interviewers as checkboxes, with the assigned ones who are no longer available marked. Those can be
 * removed but, once saved without them, not added again: the backend refuses new users who are not available.
 */
export function InterviewerPicker({ options, assigned = [], selected, onChange, error, required }: InterviewerPickerProps) {
  if (options.status === 'error') {
    return <ErrorState error={options.error} onRetry={options.reload} />
  }
  if (!options.data) {
    return <LoadingState label="Loading the interviewers" />
  }
  const available = new Set(options.data.map((option) => option.id))
  const unavailable = assigned.filter((interviewer) => !available.has(interviewer.id))
  const choices = [
    ...unavailable.map((interviewer) => ({
      value: String(interviewer.id),
      label: `${fullName(interviewer)} (${interviewer.email}), no longer available`,
    })),
    ...options.data.map((option) => ({ value: String(option.id), label: `${fullName(option)} (${option.email})` })),
  ]
  const hint = `At most ${MAX_INTERVIEWERS}${required ? ', at least one for a scheduled interview' : ''}. ${selected.length} chosen.`
  return choices.length === 0 ? (
    <p>No users have the interviewer role yet. A technical administrator can give it to users.</p>
  ) : (
    <CheckboxGroupField label="Interviewers" name="interviewerIds" hint={hint} options={choices} selected={selected} onChange={onChange} error={error} />
  )
}
