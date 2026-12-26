import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { getResults } from '../api'
import evaluationStyles from '../evaluation.module.css'
import { evaluatorName, formatScore, RECOMMENDATION_LABELS, type CompetencyResult, type SubmittedEvaluation } from '../types'
import { EvaluationContent } from './EvaluationContent'
import { QuestionNotes } from './QuestionNotes'
import { CompetencyScoresTable, ConfidentialityNotice, InterviewerProgressList, ProvisionalNotice, ResultsSummary } from './ResultsViews'

type InterviewStatus = 'DRAFT' | 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'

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
      <ConfidentialityNotice />
      {status === 'CANCELLED' && <p>The interview was cancelled. The evaluations submitted before are kept.</p>}
      <InterviewerProgressList results={results} />
      {submitted === 0 ? (
        <p className={styles.muted}>No evaluation has been submitted yet.</p>
      ) : (
        <>
          {!results.complete && <ProvisionalNotice submitted={submitted} interviewers={results.interviewers.length} />}
          <ResultsSummary results={results} showDecisionNote={false} />
          <CompetencyScoresTable results={results} captionHidden />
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

interface EvaluationDetailsProps {
  evaluation: SubmittedEvaluation
  competencies: CompetencyResult[]
  questions: readonly { questionId: number; number: number; title: string }[]
}

function EvaluationDetails({ evaluation, competencies, questions }: EvaluationDetailsProps) {
  const headingId = `evaluation-${evaluation.id}`
  return (
    <article aria-labelledby={headingId} className={evaluationStyles.resultEvaluation}>
      <h4 id={headingId}>{evaluatorName(evaluation.interviewer)}</h4>
      <p>
        Submitted <DateTime value={evaluation.submittedAt} /> · Recommendation: {RECOMMENDATION_LABELS[evaluation.recommendation]} · Own
        overall score: {formatScore(evaluation.overallScore)} of 5
      </p>
      <EvaluationContent
        competencies={competencies}
        scores={evaluation.scores}
        caption={`Scores and evidence of ${evaluatorName(evaluation.interviewer)}`}
        captionHidden
        generalFeedback={evaluation.generalFeedback}
        strengths={evaluation.strengths}
        weaknesses={evaluation.weaknesses}
        beforeTexts={
          <QuestionNotes
            questions={questions}
            marks={evaluation.questions}
            caption={`Question scores of ${evaluatorName(evaluation.interviewer)}`}
            captionHidden
          />
        }
      />
    </article>
  )
}
