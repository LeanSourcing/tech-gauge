import { DateTime } from '../../../shared/components/DateTime'
import { StatusBadge, type BadgeTone } from '../../../shared/components/StatusBadge'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import {
  evaluatorName,
  formatScore,
  PROGRESS_LABELS,
  RECOMMENDATION_LABELS,
  SCORE_MEANINGS,
  SCORES,
  type CompetencyResult,
  type EvaluationProgress,
  type Evaluator,
  type InterviewerProgress,
  type Recommendation,
} from '../types'

/**
 * The parts of an interview's results that HR's view (EVA-07) and the interview report (RPT-04) show alike, from the
 * backend's results: nothing is calculated here.
 */
export interface ResultsView {
  interviewers: readonly InterviewerProgress[]
  /** The submitted evaluations, for their interviewers and recommendations. */
  evaluations: readonly { id: number; interviewer: Evaluator; recommendation: Recommendation }[]
  competencies: readonly CompetencyResult[]
  overallScore: number | null
  mandatoryThresholdsMet: boolean | null
}

const PROGRESS_TONES: Record<EvaluationProgress, BadgeTone> = {
  NOT_STARTED: 'neutral',
  IN_PROGRESS: 'warning',
  SUBMITTED: 'success',
}

/** HR's view puts these under its "Evaluations" heading (3); the report directly under the page's title (2). */
type HeadingLevel = 2 | 3

function Heading({ level, children }: { level: HeadingLevel; children: string }) {
  return level === 2 ? <h2>{children}</h2> : <h3>{children}</h3>
}

/** Above HR's results and the report alike. */
export function ConfidentialityNotice() {
  return <p className={styles.muted}>Interviewer feedback is confidential: do not share it with the candidate.</p>
}

/** While some interviewers have not submitted, the results use the submitted evaluations only (S4). */
export function ProvisionalNotice({ submitted, interviewers }: { submitted: number; interviewers: number }) {
  return (
    <p className={evaluationStyles.provisional}>
      Provisional: {submitted} of {interviewers} interviewers have submitted. The results use the submitted evaluations only.
    </p>
  )
}

/** Every assigned interviewer with how far they are. */
export function InterviewerProgressList({ results, headingLevel = 3 }: { results: ResultsView; headingLevel?: HeadingLevel }) {
  return (
    <>
      <Heading level={headingLevel}>Interviewers</Heading>
      {results.interviewers.length === 0 ? (
        <p className={styles.muted}>No interviewers are assigned.</p>
      ) : (
        <ul aria-label="Progress of the interviewers">
          {results.interviewers.map((interviewer) => (
            <li key={interviewer.id}>
              {evaluatorName(interviewer)}:{' '}
              <StatusBadge tone={PROGRESS_TONES[interviewer.progress]}>{PROGRESS_LABELS[interviewer.progress]}</StatusBadge>
              {interviewer.submittedAt && (
                <>
                  {' '}
                  <DateTime value={interviewer.submittedAt} />
                </>
              )}
            </li>
          ))}
        </ul>
      )}
    </>
  )
}

/** The overall score, the mandatory thresholds and each recommendation, kept apart. */
export function ResultsSummary({
  results,
  headingLevel = 3,
  showDecisionNote = true,
}: {
  results: ResultsView
  headingLevel?: HeadingLevel
  /** The note that the scores inform the hiring decision and people make it; left out on the interview page. */
  showDecisionNote?: boolean
}) {
  const notMet = results.competencies.filter((competency) => competency.mandatory && competency.thresholdMet === false)
  // The backend counts a mandatory competency without a minimum as met; "Met" would suggest that something was checked
  const anyMinimum = results.competencies.some((competency) => competency.mandatory && competency.minimumScore !== null)
  return (
    <>
      <Heading level={headingLevel}>Results</Heading>
      <dl className={styles.details}>
        <dt>Overall score</dt>
        <dd>{results.overallScore !== null ? `${formatScore(results.overallScore)} of 5` : '–'}</dd>
        <dt>Mandatory thresholds</dt>
        <dd>
          {results.mandatoryThresholdsMet === null ? (
            '–'
          ) : results.mandatoryThresholdsMet && !anyMinimum ? (
            <span className={styles.muted}>No minimum set</span>
          ) : results.mandatoryThresholdsMet ? (
            <StatusBadge tone="success">Met</StatusBadge>
          ) : (
            <>
              <StatusBadge tone="warning">Not met</StatusBadge> {notMet.map((competency) => competency.name).join(', ')}
            </>
          )}
        </dd>
        <dt>Recommendations</dt>
        <dd>
          <ul className={evaluationStyles.plainList}>
            {results.evaluations.map((evaluation) => (
              <li key={evaluation.id}>
                {evaluatorName(evaluation.interviewer)}: {RECOMMENDATION_LABELS[evaluation.recommendation]}
              </li>
            ))}
          </ul>
        </dd>
      </dl>
      {showDecisionNote && (
        <p className={styles.muted}>
          The overall score and the mandatory thresholds are separate results. They inform the hiring decision; people make it.
        </p>
      )}
    </>
  )
}

/** Each competency with its weight, minimum, individual and combined scores, threshold and disagreements. */
export function CompetencyScoresTable({ results, captionHidden }: { results: ResultsView; captionHidden?: boolean }) {
  const evaluators = results.evaluations.map((evaluation) => evaluation.interviewer)
  // Only interviewers who submitted have scores, so only they can be below a minimum
  const names = new Map(evaluators.map((evaluator) => [evaluator.id, evaluatorName(evaluator)]))
  return (
    <>
      <table>
        <caption className={captionHidden ? 'visually-hidden' : undefined}>Scores by competency</caption>
        <thead>
          <tr>
            <th scope="col">Competency</th>
            <th scope="col">Weight</th>
            <th scope="col">Minimum score</th>
            {evaluators.map((evaluator) => (
              <th key={evaluator.id} scope="col">
                {evaluatorName(evaluator)}
              </th>
            ))}
            <th scope="col">Combined</th>
            <th scope="col">Threshold</th>
            <th scope="col">Notes</th>
          </tr>
        </thead>
        <tbody>
          {results.competencies.map((competency) => (
            <tr key={competency.competencyId}>
              <th scope="row">{competency.name}</th>
              <td>{competency.weight}%</td>
              <td>{minimum(competency)}</td>
              {evaluators.map((evaluator) => (
                <td key={evaluator.id}>{individualScore(competency, evaluator.id)}</td>
              ))}
              <td>{competency.combinedScore !== null ? formatScore(competency.combinedScore) : '–'}</td>
              <td>
                {competency.thresholdMet === null ? (
                  '–'
                ) : competency.thresholdMet ? (
                  <StatusBadge tone="success">Met</StatusBadge>
                ) : (
                  <StatusBadge tone="warning">Not met</StatusBadge>
                )}
              </td>
              <td>
                {competency.interviewersDisagree || competency.interviewersBelowMinimum.length > 0 ? (
                  <ul className={evaluationStyles.plainList}>
                    {competency.interviewersDisagree && (
                      <li>
                        <StatusBadge tone="warning">Interviewers disagree</StatusBadge>
                      </li>
                    )}
                    {competency.interviewersBelowMinimum.length > 0 && (
                      <li>Below minimum: {competency.interviewersBelowMinimum.flatMap((id) => names.get(id) ?? []).join(', ')}</li>
                    )}
                  </ul>
                ) : (
                  '–'
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className={styles.muted}>
        Scores: {SCORES.map((score) => `${score} ${SCORE_MEANINGS[score].toLowerCase()}`).join(' · ')}. Interviewers
        disagree when two scores are 2 or more apart.
      </p>
    </>
  )
}

/** One interviewer's score of a competency, with two decimals like the combined ones (K8), or a dash. */
function individualScore(competency: CompetencyResult, interviewerId: number): string {
  const score = competency.scores.find((item) => item.interviewerId === interviewerId)?.score
  return score === undefined ? '–' : formatScore(score)
}

function minimum(competency: CompetencyResult): string {
  if (!competency.mandatory) {
    return 'Not mandatory'
  }
  return competency.minimumScore !== null ? `${competency.minimumScore} (mandatory)` : 'Mandatory, no minimum'
}
