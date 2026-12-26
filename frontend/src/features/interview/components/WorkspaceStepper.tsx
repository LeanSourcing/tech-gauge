import { Link } from 'react-router'
import stepperStyles from '../../../shared/styles/stepper.module.css'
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
 * marked, and each one says how far it is. Shown as tabs on top of the step's panel, the current one joined to it; the
 * status is on its own line, read as "2 Java and JVM: 1 of 2 marked".
 */
export function WorkspaceStepper({ steps, current }: { steps: readonly WorkspaceStep[]; current: string }) {
  return (
    <nav aria-label="Interview steps">
      <ol className={stepperStyles.stepper}>
        {steps.map((step, index) => (
          <li key={step.id}>
            <Link to={stepSearch(step.id)} aria-current={step.id === current ? 'step' : undefined}>
              <span className={stepperStyles.stepNumber}>{index + 1}</span>{' '}
              <span className={stepperStyles.stepText}>
                <span className={stepperStyles.stepTitle}>{step.title}</span>
                {step.status && (
                  <span className={stepperStyles.stepStatus}>
                    <span className="visually-hidden">: </span>
                    {step.status}
                  </span>
                )}
              </span>
            </Link>
          </li>
        ))}
      </ol>
    </nav>
  )
}
