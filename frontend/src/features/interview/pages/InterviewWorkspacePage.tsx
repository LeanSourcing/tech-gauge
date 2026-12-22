import { Link } from 'react-router'
import { ApiError } from '../../../shared/api/problem'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import styles from '../../../shared/styles/pages.module.css'
import { EVALUATION_ANCHOR, EvaluationSection } from '../../evaluation/components/EvaluationSection'
import { getWorkspace } from '../api'
import { WorkspaceQuestionView } from '../components/WorkspaceQuestionView'
import interviewStyles from '../interview.module.css'
import {
  fullName,
  INTERVIEW_STATUS_LABELS,
  INTERVIEW_STATUS_TONES,
  questionAnchor,
  questionsByCompetency,
  type InterviewCompetency,
  type InterviewWorkspace,
} from '../types'

function competencySummary(competency: InterviewCompetency): string {
  const mandatory = competency.mandatory
    ? `mandatory${competency.minimumScore !== null ? `, minimum score ${competency.minimumScore}` : ''}`
    : 'not mandatory'
  return `${CATEGORY_LABELS[competency.category]} · weight ${competency.weight}% · ${mandatory}`
}

/**
 * Assigned interviewers only: the interview with the full content of its questions, grouped by competency, read-only
 * (I46, I47), followed by the caller's own evaluation (EVA-06). Starting and completing stay with HR. Any interview the
 * caller may not see is answered with 404.
 */
export function InterviewWorkspacePage() {
  const id = useIdParam()
  const loaded = useAsync((signal) => getWorkspace(id, signal), id)
  // Only the interview in the address, and never next to an error about it
  const workspace = loaded.status !== 'error' && loaded.data?.id === id ? loaded.data : undefined
  const notFound = loaded.status === 'error' && loaded.error instanceof ApiError && loaded.error.status === 404

  return (
    <>
      <p>
        <Link to="/my-interviews">My interviews</Link>
      </p>
      <h1 tabIndex={-1}>{workspace ? `Interview with ${workspace.candidate.fullName}` : 'Interview'}</h1>
      {notFound ? (
        // The same words for every interview the user may not see, unlike the backend's message, which names the ID (I48)
        <p role="alert" className={styles.error}>
          This interview was not found or is not assigned to you.
        </p>
      ) : (
        loaded.status === 'error' && <ErrorState error={loaded.error} onRetry={loaded.reload} />
      )}
      {!workspace ? loaded.status !== 'error' && <LoadingState label="Loading the interview" /> : <Workspace workspace={workspace} />}
    </>
  )
}

function Workspace({ workspace }: { workspace: InterviewWorkspace }) {
  const { groups, others } = questionsByCompetency(workspace)
  const numbers = new Map(workspace.questions.map((question, index) => [question.questionId, index + 1]))
  const sections = [
    ...groups.map(({ competency, questions }) => ({ key: String(competency.competencyId), title: competency.name, summary: competencySummary(competency), questions })),
    ...(others.length > 0 ? [{ key: 'others', title: 'Other questions', summary: null, questions: others }] : []),
  ]
  return (
    <>
      <dl className={styles.details}>
        <dt>Status</dt>
        <dd>
          <StatusBadge tone={INTERVIEW_STATUS_TONES[workspace.status]}>{INTERVIEW_STATUS_LABELS[workspace.status]}</StatusBadge>
        </dd>
        <dt>Engineering role</dt>
        <dd>{workspace.engineeringRole.name}</dd>
        <dt>Template</dt>
        <dd>
          {workspace.templateName} <span className={styles.muted}>(as of version {workspace.templateVersion})</span>
        </dd>
        <dt>Time</dt>
        <dd>
          <DateTime value={workspace.scheduledAt} />
        </dd>
        <dt>Duration</dt>
        <dd>{workspace.durationMinutes} minutes</dd>
        <dt>Interviewers</dt>
        <dd>
          <ul className={interviewStyles.names}>
            {workspace.interviewers.map((interviewer) => (
              <li key={interviewer.id}>{fullName(interviewer)}</li>
            ))}
          </ul>
        </dd>
      </dl>
      <p className={interviewStyles.confidential}>
        Expected answers and rubrics are confidential: they are for the interviewers of this interview only. Do not share
        them with the candidate.
      </p>
      <p>
        <a href={`#${EVALUATION_ANCHOR}`}>Go to your evaluation</a>
      </p>
      {workspace.questions.length === 0 ? (
        <p className={styles.muted}>This interview has no questions.</p>
      ) : (
        <>
          <nav aria-label="Contents">
            <h2>Contents</h2>
            <ol className={interviewStyles.contents}>
              {sections.map((section) => (
                <li key={section.key}>
                  {section.title}
                  {section.questions.length === 0 ? (
                    <span className={styles.muted}> (no questions)</span>
                  ) : (
                    <ol>
                      {section.questions.map((question) => (
                        <li key={question.questionId}>
                          <a href={`#${questionAnchor(question)}`}>
                            {numbers.get(question.questionId)}. {question.title}
                          </a>
                        </li>
                      ))}
                    </ol>
                  )}
                </li>
              ))}
            </ol>
          </nav>
          {sections.map((section) => (
            <section key={section.key} aria-labelledby={`competency-${section.key}`}>
              <h2 id={`competency-${section.key}`}>{section.title}</h2>
              {section.summary && <p className={styles.muted}>{section.summary}</p>}
              {section.questions.length === 0 ? (
                <p className={styles.muted}>No questions for this competency.</p>
              ) : (
                section.questions.map((question) => (
                  <WorkspaceQuestionView key={question.questionId} question={question} number={numbers.get(question.questionId) ?? 0} />
                ))
              )}
            </section>
          ))}
        </>
      )}
      <EvaluationSection
        interviewId={workspace.id}
        status={workspace.status}
        competencies={workspace.competencies.map((competency) => ({
          competencyId: competency.competencyId,
          name: competency.name,
          summary: competencySummary(competency),
        }))}
      />
    </>
  )
}
