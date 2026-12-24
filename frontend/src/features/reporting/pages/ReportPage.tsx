import { Link } from 'react-router'
import { ApiError } from '../../../shared/api/problem'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import styles from '../../../shared/styles/pages.module.css'
import { useHasRole } from '../../auth/useAuth'
import { EvaluationContent } from '../../evaluation/components/EvaluationContent'
import {
  CompetencyScoresTable,
  ConfidentialityNotice,
  InterviewerProgressList,
  ProvisionalNotice,
  ResultsSummary,
} from '../../evaluation/components/ResultsViews'
import evaluationStyles from '../../evaluation/evaluation.module.css'
import { evaluatorName, formatScore, RECOMMENDATION_LABELS } from '../../evaluation/types'
import { getReport } from '../api'
import { ReportQuestionScores } from '../components/ReportQuestionScores'
import type { InterviewReport, ReportEvaluation } from '../types'

/**
 * The report of a completed interview (RPT-04, R3), for HR and the interview's hiring managers: the interview, the
 * interviewers' progress, the backend's results and every submitted evaluation. The same views as HR's results; nothing
 * is calculated here. HR returns to the interview, a hiring manager to their reports; a user with both roles sees the
 * page as HR, as the backend gives HR every report.
 */
export function ReportPage() {
  const id = useIdParam()
  const hr = useHasRole('HR')
  const loaded = useAsync((signal) => getReport(id, signal), id)
  const report = loaded.status !== 'error' && loaded.data?.interviewId === id ? loaded.data : undefined
  const failure = loaded.status === 'error' && loaded.error instanceof ApiError ? loaded.error.status : null

  return (
    <>
      <p>{hr ? <Link to={`/interviews/${id}`}>Back to the interview</Link> : <Link to="/reports">All reports</Link>}</p>
      <h1 tabIndex={-1}>{report ? `Interview report: ${report.candidate.fullName}` : 'Interview report'}</h1>
      {failure === 404 ? (
        // The same words for every interview the user may not see, unlike the backend's message, which names the ID.
        // HR may see every interview: for HR it does not exist.
        <p role="alert" className={styles.error}>
          {hr ? 'This report was not found.' : "This report was not found, or you are not one of the interview's hiring managers."}
        </p>
      ) : failure === 409 ? (
        <p role="alert">The report is available once the interview is completed.</p>
      ) : (
        loaded.status === 'error' && <ErrorState error={loaded.error} onRetry={loaded.reload} />
      )}
      {!report ? (
        loaded.status !== 'error' && <LoadingState label="Loading the report" />
      ) : (
        <Report report={report} hr={hr} />
      )}
    </>
  )
}

function Report({ report, hr }: { report: InterviewReport; hr: boolean }) {
  const submitted = report.evaluations.length
  return (
    <>
      <ConfidentialityNotice />
      <dl className={styles.details}>
        <dt>Candidate</dt>
        <dd>{hr ? <Link to={`/candidates/${report.candidate.id}`}>{report.candidate.fullName}</Link> : report.candidate.fullName}</dd>
        <dt>Engineering role</dt>
        <dd>
          {report.engineeringRole.name} <span className={styles.muted}>({report.engineeringRole.seniorityLevel})</span>
        </dd>
        <dt>Template</dt>
        <dd>
          {report.templateName} <span className={styles.muted}>(as of version {report.templateVersion})</span>
        </dd>
        <dt>Time</dt>
        <dd>{report.scheduledAt ? <DateTime value={report.scheduledAt} /> : '–'}</dd>
        <dt>Duration</dt>
        <dd>{report.durationMinutes} minutes</dd>
      </dl>
      <InterviewerProgressList results={report} headingLevel={2} />
      {submitted === 0 ? (
        <p className={styles.muted}>No evaluation was submitted for this interview.</p>
      ) : (
        <>
          {!report.complete && <ProvisionalNotice submitted={submitted} interviewers={report.interviewers.length} />}
          <ResultsSummary results={report} headingLevel={2} />
          <CompetencyScoresTable results={report} />
          <h2>Submitted evaluations</h2>
          {report.evaluations.map((evaluation) => (
            <ReportedEvaluation key={evaluation.id} evaluation={evaluation} report={report} />
          ))}
        </>
      )}
    </>
  )
}

function ReportedEvaluation({ evaluation, report }: { evaluation: ReportEvaluation; report: InterviewReport }) {
  const headingId = `evaluation-${evaluation.id}`
  const name = evaluatorName(evaluation.interviewer)
  return (
    <article aria-labelledby={headingId} className={evaluationStyles.evaluation}>
      <h3 id={headingId}>{name}</h3>
      <p>
        Submitted <DateTime value={evaluation.submittedAt} /> · Recommendation: {RECOMMENDATION_LABELS[evaluation.recommendation]} · Own
        overall score: {formatScore(evaluation.overallScore)} of 5
      </p>
      <EvaluationContent
        competencies={report.competencies}
        scores={evaluation.scores}
        caption={`Scores and evidence of ${name}`}
        captionHidden
        generalFeedback={evaluation.generalFeedback}
        strengths={evaluation.strengths}
        weaknesses={evaluation.weaknesses}
      />
      <ReportQuestionScores questions={evaluation.questions} caption={`Question scores of ${name}`} />
    </article>
  )
}
