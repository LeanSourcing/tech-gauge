import type { ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router'
import stepperStyles from '../../../shared/styles/stepper.module.css'
import evaluationStyles from '../evaluation.module.css'
import { evaluatorName, formatScore, RECOMMENDATION_LABELS, type Evaluator, type Recommendation } from '../types'

/** What the tabs say about an evaluation; HR's results and the report have more of it. */
interface TabbedEvaluation {
  id: number
  interviewer: Evaluator
  recommendation: Recommendation
  overallScore: number
}

interface EvaluationTabsProps<T extends TabbedEvaluation> {
  evaluations: readonly T[]
  /** The content of one evaluation's panel; its heading has the ID `evaluation-<id>`, which names the panel. */
  children: (evaluation: T) => ReactNode
  /** An extra class of every panel. */
  panelClassName?: string
}

/**
 * The submitted evaluations as tabs on top of the selected one's panel, like the steps of the workspace. The selection is
 * in the address (`?evaluation=<id>`), so it survives a reload and can be linked; the first one is shown without it, and
 * so when the ID is not one of the evaluations. Every panel is in the page, the other ones hidden, so that the printed
 * page lists them all, without the tabs.
 */
export function EvaluationTabs<T extends TabbedEvaluation>({ evaluations, children, panelClassName }: EvaluationTabsProps<T>) {
  const [params] = useSearchParams()
  const requested = params.get('evaluation')
  const selected = evaluations.find((evaluation) => String(evaluation.id) === requested) ?? evaluations[0]
  return (
    <>
      <nav aria-label="Submitted evaluations of the interviewers" className="no-print">
        <ol className={stepperStyles.stepper}>
          {evaluations.map((evaluation, index) => (
            <li key={evaluation.id}>
              <Link to={{ search: `?evaluation=${evaluation.id}` }} aria-current={evaluation.id === selected.id ? 'true' : undefined}>
                <span className={stepperStyles.stepNumber}>{index + 1}</span>{' '}
                <span className={stepperStyles.stepText}>
                  <span className={stepperStyles.stepTitle}>{evaluatorName(evaluation.interviewer)}</span>
                  <span className={stepperStyles.stepStatus}>
                    <span className="visually-hidden">: </span>
                    Recommendation: {RECOMMENDATION_LABELS[evaluation.recommendation]} · {formatScore(evaluation.overallScore)} of 5
                  </span>
                </span>
              </Link>
            </li>
          ))}
        </ol>
      </nav>
      {evaluations.map((evaluation) => (
        <article
          key={evaluation.id}
          aria-labelledby={`evaluation-${evaluation.id}`}
          hidden={evaluation.id !== selected.id}
          className={[stepperStyles.stepPanel, evaluationStyles.evaluationPanel, panelClassName].filter(Boolean).join(' ')}
        >
          {children(evaluation)}
        </article>
      ))}
    </>
  )
}
