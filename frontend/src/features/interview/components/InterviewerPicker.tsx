import type { AsyncResult } from '../../../shared/hooks/useAsync'
import { MAX_INTERVIEWERS, type Interviewer, type InterviewerOption } from '../types'
import { UserPicker } from './UserPicker'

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

/** The available interviewers as checkboxes, with the assigned ones who are no longer available marked. */
export function InterviewerPicker({ required, ...props }: InterviewerPickerProps) {
  return (
    <UserPicker
      {...props}
      label="Interviewers"
      name="interviewerIds"
      hint={`At most ${MAX_INTERVIEWERS}${required ? ', at least one for a scheduled interview' : ''}. ${props.selected.length} chosen.`}
      loadingSubject="the interviewers"
      noUsersMessage="No users have the interviewer role yet. A technical administrator can give it to users."
    />
  )
}
