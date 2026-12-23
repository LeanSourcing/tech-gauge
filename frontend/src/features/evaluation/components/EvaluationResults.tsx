import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusBadge, type BadgeTone } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { getResults } from '../api'
import evaluationStyles from '../evaluation.module.css'
import {
  formatScore,
  PROGRESS_LABELS,
  RECOMMENDATION_LABELS,
  SCORE_MEANINGS,
  SCORES,
  type CompetencyResult,
  type EvaluationProgress,
  type Evaluator,
  type EvaluationResults as Results,
  type SubmittedEvaluation,
} from '../types'
import { EvaluationContent } from './EvaluationContent'
import { QuestionNotes } from './QuestionNotes'

type InterviewStatus = 'DRAFT' | 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'

const PROGRESS_TONES: Record<EvaluationProgress, BadgeTone> = {
  NOT_STARTED: 'neutral',
  IN_PROGRESS: 'warning',
  SUBMITTED: 'success',
}

function name(person: Evaluator): string {
  return `${person.firstName} ${person.lastName}`
}

interface EvaluationResultsProps {
  interviewId: number
  status: InterviewStatus
  /** The interview's questions in its order (titles only), for the question notes (R7). */
  questions: readonly { questionId: number; title: string }[]
}

/**
 * HR's view of the interview's evaluations (EVA-07): who has submitted, the backend's results and every submitted
 * evaluation in full. The individual scores stay next to the combined ones, and the overall score and the mandatory
 * thresholds are separate results; neither decides the hiring (`requirements.md` §4.8, §4.9). Nothing is calculated
 * here. Drafts are never shown: the backend sends only their progress.
 */
export function EvaluationResults({ interviewId, status, questions }: EvaluationResultsProps) {
  return (
    <section aria-labelledby="evaluations" className={evaluationStyles.results}>
      <h2 id="evaluations">Evaluations</h2>
      {status === 'DRAFT' || status === 'SCHEDULED' ? (
        <p className={styles.muted}>Evaluations start once the interview is in progress.</p>
      ) : (
        <LoadedResults interviewId={interviewId} status={status} questions={questions} />
      )}
    </section>
  )
}

function LoadedResults({ interviewId, status, questions }: EvaluationResultsProps) {
  // Loaded again when HR changes the status on the page
  const loaded = useAsync((signal) => getResults(interviewId, signal), `${interviewId}:${status}`)
  if (loaded.status === 'error') {
    return <ErrorState error={loaded.error} onRetry={loaded.reload} />
  }
  if (loaded.status === 'loading' || loaded.data.interviewId !== interviewId) {
    return <LoadingState label="Loading the evaluations" />
  }
  const results = loaded.data
  const submitted = results.evaluations.length
  return (
    <>
      <p className={styles.muted}>Interviewer feedback is confidential: do not share it with the candidate.</p>
      {status === 'CANCELLED' && <p>The interview was cancelled. The evaluations submitted before are kept.</p>}
      <Progress results={results} />
      {submitted === 0 ? (
        <p className={styles.muted}>No evaluation has been submitted yet.</p>
      ) : (
        <>
          {!results.complete && (
            <p className={evaluationStyles.provisional}>
              Provisional: {submitted} of {results.interviewers.length} interviewers have submitted. The results use the submitted
              evaluations only.
            </p>
          )}
          <Summary results={results} />
          <CompetencyTable results={results} />
          <h3>Submitted evaluations</h3>
          {results.evaluations.map((evaluation) => (
            <EvaluationDetails
              key={evaluation.id}
              evaluation={evaluation}
              competencies={results.competencies}
              questions={questions.map((question, index) => ({ ...question, number: index + 1 }))}
            />
          ))}
        </>
      )}
    </>
  )
}

function Progress({ results }: { results: Results }) {
  return (
    <>
      <h3>Interviewers</h3>
      {results.interviewers.length === 0 ? (
        <p className={styles.muted}>No interviewers are assigned.</p>
      ) : (
        <ul aria-label="Progress of the interviewers">
          {results.interviewers.map((interviewer) => (
            <li key={interviewer.id}>
              {name(interviewer)}:{' '}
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

function Summary({ results }: { results: Results }) {
  const notMet = results.competencies.filter((competency) => competency.mandatory && competency.thresholdMet === false)
  // The backend counts a mandatory competency without a minimum as met; "Met" would suggest that something was checked
  const anyMinimum = results.competencies.some((competency) => competency.mandatory && competency.minimumScore !== null)
  return (
    <>
      <h3>Results</h3>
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
                {name(evaluation.interviewer)}: {RECOMMENDATION_LABELS[evaluation.recommendation]}
              </li>
            ))}
          </ul>
        </dd>
      </dl>
      <p className={styles.muted}>
        The overall score and the mandatory thresholds are separate results. They inform the hiring decision; people make it.
      </p>
    </>
  )
}

function CompetencyTable({ results }: { results: Results }) {
  const evaluators = results.evaluations.map((evaluation) => evaluation.interviewer)
  // Only interviewers who submitted have scores, so only they can be below a minimum
  const names = new Map(evaluators.map((evaluator) => [evaluator.id, name(evaluator)]))
  return (
    <>
      <table>
        <caption>Scores by competency</caption>
        <thead>
          <tr>
            <th scope="col">Competency</th>
            <th scope="col">Weight</th>
            <th scope="col">Minimum score</th>
            {evaluators.map((evaluator) => (
              <th key={evaluator.id} scope="col">
                {name(evaluator)}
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

interface EvaluationDetailsProps {
  evaluation: SubmittedEvaluation
  competencies: CompetencyResult[]
  questions: readonly { questionId: number; number: number; title: string }[]
}

function EvaluationDetails({ evaluation, competencies, questions }: EvaluationDetailsProps) {
  const headingId = `evaluation-${evaluation.id}`
  return (
    <article aria-labelledby={headingId} className={evaluationStyles.evaluation}>
      <h4 id={headingId}>{name(evaluation.interviewer)}</h4>
      <p>
        Submitted <DateTime value={evaluation.submittedAt} /> · Recommendation: {RECOMMENDATION_LABELS[evaluation.recommendation]} · Own
        overall score: {formatScore(evaluation.overallScore)} of 5
      </p>
      <EvaluationContent
        competencies={competencies}
        scores={evaluation.scores}
        caption={`Scores and evidence of ${name(evaluation.interviewer)}`}
        captionHidden
        generalFeedback={evaluation.generalFeedback}
        strengths={evaluation.strengths}
        weaknesses={evaluation.weaknesses}
      />
      <QuestionNotes
        questions={questions}
        marks={evaluation.questions}
        caption={`Question scores of ${name(evaluation.interviewer)}`}
      />
    </article>
  )
}
