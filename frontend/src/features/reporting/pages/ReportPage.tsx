import { useEffect, useState } from 'react'
import { flushSync } from 'react-dom'
import { Link } from 'react-router'
import { ApiError } from '../../../shared/api/problem'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import { LoadingState } from '../../../shared/components/LoadingState'
import { formatDayOf } from '../../../shared/format/date'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useDocumentTitle } from '../../../shared/hooks/useDocumentTitle'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useNavigationNotice } from '../../../shared/hooks/useNavigationNotice'
import styles from '../../../shared/styles/pages.module.css'
import { useAuth, useHasRole } from '../../auth/useAuth'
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
import { HiringDecisionSection } from '../components/HiringDecisionSection'
import { ReportQuestionScores } from '../components/ReportQuestionScores'
import reportStyles from '../reporting.module.css'
import { NOT_FOUND_FOR_HIRING_MANAGER, type InterviewReport, type ReportEvaluation } from '../types'

/**
 * The report of a completed interview (RPT-04, R3), for HR and the interview's hiring managers: the interview, the
 * interviewers' progress, the backend's results and every submitted evaluation. The same views as HR's results; nothing
 * is calculated here. HR returns to the interview, a hiring manager to their reports; a user with both roles sees the
 * page as HR, as the backend gives HR every report.
 *
 * Saved as PDF with the browser's print dialog (RPT-05, F1): the print styles leave out the app's frame and what only
 * makes sense on screen, and the tab's title, which the browser suggests as the file name, names the candidate.
 *
 * The final hiring decision near the top (RPT H8): the decision once recorded, or the way to record it for the
 * interview's hiring managers.
 */
export function ReportPage() {
  const id = useIdParam()
  const hr = useHasRole('HR')
  const loaded = useAsync((signal) => getReport(id, signal), id)
  const report = loaded.status !== 'error' && loaded.data?.interviewId === id ? loaded.data : undefined
  const failure = loaded.status === 'error' && loaded.error instanceof ApiError ? loaded.error.status : null
  useDocumentTitle(report ? reportTitle(report) : null)
  const [notice] = useNavigationNotice()

  return (
    <>
      <p className="no-print">{hr ? <Link to={`/interviews/${id}`}>Back to the interview</Link> : <Link to="/reports">All reports</Link>}</p>
      <h1 tabIndex={-1}>{report ? `Interview report: ${report.candidate.fullName}` : 'Interview report'}</h1>
      <LiveStatus message={notice} className={`${styles.notice} no-print`} />
      {failure === 404 ? (
        // The same words for every interview the user may not see, unlike the backend's message, which names the ID.
        // HR may see every interview: for HR it does not exist.
        <p role="alert" className={styles.error}>
          {hr ? 'This report was not found.' : NOT_FOUND_FOR_HIRING_MANAGER}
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

/** "Interview report – Maria Jensen – Dec 18, 2026", the suggested file name of the PDF (F5). */
function reportTitle(report: InterviewReport): string {
  return ['Interview report', report.candidate.fullName, ...(report.scheduledAt ? [formatDayOf(report.scheduledAt)] : [])].join(' – ')
}

function Report({ report, hr }: { report: InterviewReport; hr: boolean }) {
  const submitted = report.evaluations.length
  return (
    <>
      <div className={`${styles.actions} no-print`}>
        <button type="button" onClick={() => window.print()}>
          Print or save as PDF
        </button>
      </div>
      <PrintedBy />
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
      <HiringDecisionSection report={report} hr={hr} />
      <InterviewerProgressList results={report} headingLevel={2} />
      {submitted === 0 ? (
        <p className={styles.muted}>No evaluation was submitted for this interview.</p>
      ) : (
        <>
          {!report.complete && <ProvisionalNotice submitted={submitted} interviewers={report.interviewers.length} />}
          <ResultsSummary results={report} headingLevel={2} showDecisionNote={false} />
          <CompetencyScoresTable results={report} captionHidden />
          <section aria-labelledby="submitted-evaluations" className={reportStyles.evaluations}>
            <h2 id="submitted-evaluations">Submitted evaluations</h2>
            {report.evaluations.map((evaluation) => (
              <ReportedEvaluation key={evaluation.id} evaluation={evaluation} report={report} />
            ))}
          </section>
        </>
      )}
    </>
  )
}

function ReportedEvaluation({ evaluation, report }: { evaluation: ReportEvaluation; report: InterviewReport }) {
  const headingId = `evaluation-${evaluation.id}`
  const name = evaluatorName(evaluation.interviewer)
  return (
    <article aria-labelledby={headingId} className={`${evaluationStyles.resultEvaluation} ${reportStyles.evaluation}`}>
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
        beforeTexts={<ReportQuestionScores questions={evaluation.questions} caption={`Question scores of ${name}`} captionHidden />}
      />
    </article>
  )
}

/**
 * On paper only: who printed the report and when (F3). The time is taken again whenever the page is printed, and
 * rendered at once: the browser lays out the page for print right after `beforeprint`, before React would otherwise
 * render the update (review of Step 45).
 */
function PrintedBy() {
  const { state } = useAuth()
  const [printedAt, setPrintedAt] = useState(() => new Date().toISOString())
  useEffect(() => {
    const update = () => flushSync(() => setPrintedAt(new Date().toISOString()))
    window.addEventListener('beforeprint', update)
    return () => window.removeEventListener('beforeprint', update)
  }, [])
  const user = state.status === 'authenticated' ? state.user : null
  return (
    <p className={`print-only ${styles.muted}`}>
      Printed <DateTime value={printedAt} />
      {user && ` by ${user.firstName} ${user.lastName}`}
    </p>
  )
}
