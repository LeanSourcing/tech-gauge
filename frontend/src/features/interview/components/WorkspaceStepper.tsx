import { Link } from 'react-router'
import interviewStyles from '../interview.module.css'
import { stepSearch } from '../types'

export interface WorkspaceStep {
  /** In the address: `overview`, a competency's ID, `others` or `summary`. */
  id: string
  title: string
  /** Written out, never only shown as an icon or colour, such as "score 4". */
  status: string | null
}

/**
 * The steps of the workspace as a navigation list (W7): every step can be opened in any order, the current one is
 * marked, and each one says how far it is.
 */
export function WorkspaceStepper({ steps, current }: { steps: readonly WorkspaceStep[]; current: string }) {
  return (
    <nav aria-label="Interview steps">
      <ol className={interviewStyles.stepper}>
        {steps.map((step, index) => (
          <li key={step.id}>
            <Link to={stepSearch(step.id)} aria-current={step.id === current ? 'step' : undefined}>
              <span className={interviewStyles.stepNumber}>{index + 1}</span> {step.title}
              {step.status && <span className={interviewStyles.stepStatus}>: {step.status}</span>}
            </Link>
          </li>
        ))}
      </ol>
    </nav>
  )
}
