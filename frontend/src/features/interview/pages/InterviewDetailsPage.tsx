import { useId, useState } from 'react'
import { Link } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { StatusFeedback } from '../../../shared/components/StatusFeedback'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { DIFFICULTY_LABELS, TYPE_LABELS } from '../../../shared/domain/questionMetadata'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useStatusChange } from '../../../shared/hooks/useStatusChange'
import styles from '../../../shared/styles/pages.module.css'
import { EvaluationResults } from '../../evaluation/components/EvaluationResults'
import { changeInterviewStatus, getInterview } from '../api'
import interviewStyles from '../interview.module.css'
import {
  canChangeHiringManagers,
  fullName,
  INTERVIEW_STATUS_ACTIONS,
  INTERVIEW_STATUS_CHANGES,
  INTERVIEW_STATUS_LABELS,
  INTERVIEW_STATUS_TONES,
  isEditable,
  isFinal,
  schedulingIssues,
  type Interview,
  type Interviewer,
  type InterviewStatus,
} from '../types'

type Target = Exclude<InterviewStatus, 'DRAFT'>

const NOTICES: Record<Target, string> = {
  SCHEDULED: 'The interview is now scheduled.',
  IN_PROGRESS: 'The interview has started.',
  COMPLETED: 'The interview is now completed.',
  CANCELLED: 'The interview has been cancelled.',
}

/** "Go back" closes the dialog: "Cancel" next to "Cancel interview" would be unclear. */
const CONFIRMATIONS: Record<'COMPLETED' | 'CANCELLED', { title: string; message: string; confirmLabel: string }> = {
  COMPLETED: {
    title: 'Complete this interview?',
    message: 'A completed interview cannot be changed, restarted or cancelled.',
    confirmLabel: 'Complete the interview',
  },
  CANCELLED: {
    title: 'Cancel this interview?',
    message: 'A cancelled interview cannot be changed or scheduled again. A new attempt is a new interview.',
    confirmLabel: 'Cancel the interview',
  },
}

/**
 * HR only: the interview with its evaluations (EVA-07) and its copy of the template's competencies and questions (never
 * the questions' content).
 * Only the status changes the backend allows are offered; completing and cancelling are final, so they are confirmed
 * first.
 */
export function InterviewDetailsPage() {
  const id = useIdParam()
  const issuesId = useId()
  const loaded = useAsync((signal) => getInterview(id, signal), id)
  const status = useStatusChange(
    id,
    loaded,
    (target: Target, version) => changeInterviewStatus(id, { status: target, version }),
    (target) => NOTICES[target],
  )
  // Two confirmations, so the target is kept here rather than in the hook's single `confirming` flag
  const [pending, setPending] = useState<'COMPLETED' | 'CANCELLED' | null>(null)
  const { data } = status
  // Checked when the page renders: if the time passes while the page is open, the backend refuses and says why (I29)
  const issues = data?.status === 'DRAFT' ? schedulingIssues(data) : []

  function requestChange(target: Target) {
    if (target === 'COMPLETED' || target === 'CANCELLED') {
      setPending(target)
    } else {
      void status.changeStatus(target)
    }
  }

  return (
    <>
      <p>
        <Link to="/interviews">All interviews</Link>
      </p>
      <h1 tabIndex={-1}>{data ? `Interview with ${data.candidate.fullName}` : 'Interview'}</h1>
      <StatusFeedback notice={status.notice} error={status.error} onReload={status.reload} />
      {status.loadError !== null && <ErrorState error={status.loadError} onRetry={status.reload} />}
      {!data ? (
        status.loadError === null && <LoadingState label="Loading the interview" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={status.loading}>
            <dt>Status</dt>
            <dd>
              <StatusBadge tone={INTERVIEW_STATUS_TONES[data.status]}>{INTERVIEW_STATUS_LABELS[data.status]}</StatusBadge>
            </dd>
            <dt>Candidate</dt>
            <dd>
              <Link to={`/candidates/${data.candidate.id}`}>{data.candidate.fullName}</Link>
            </dd>
            <dt>Engineering role</dt>
            <dd>
              {data.engineeringRole.name}
              {!data.engineeringRole.active && <span className={styles.muted}> (inactive)</span>}
            </dd>
            <dt>Template</dt>
            <dd>
              {data.templateName} <span className={styles.muted}>(as of version {data.templateVersion}, when the interview was created)</span>
            </dd>
            <dt>Time</dt>
            <dd>{data.scheduledAt ? <DateTime value={data.scheduledAt} /> : <span className={styles.muted}>Not planned yet</span>}</dd>
            <dt>Duration</dt>
            <dd>{data.durationMinutes} minutes</dd>
            <dt>Interviewers</dt>
            <dd>
              <People people={data.interviewers} />
            </dd>
            <dt>Hiring managers</dt>
            <dd>
              <People people={data.hiringManagers} />
            </dd>
            <dt>Created</dt>
            <dd>
              <DateTime value={data.createdAt} />
            </dd>
            <dt>Last changed</dt>
            <dd>
              <DateTime value={data.updatedAt} />
            </dd>
          </dl>
          {isFinal(data.status) && (
            <p className={styles.muted}>
              {data.status === 'COMPLETED'
                ? 'The time, the interviewers and the status of a completed interview cannot be changed.'
                : 'Cancelled interviews cannot be changed.'}
            </p>
          )}
          {(data.status === 'COMPLETED' || canChangeHiringManagers(data.status)) && (
            <div className={styles.actions}>
              {/* Only a completed interview has a report (RPT P3) */}
              {data.status === 'COMPLETED' && (
                <Link to={`/reports/${data.id}`} className="secondary">
                  View report
                </Link>
              )}
              {isEditable(data.status) && (
                <>
                  <Link to="edit" className="secondary">
                    Edit time
                  </Link>
                  <Link to="interviewers" className="secondary">
                    Change interviewers
                  </Link>
                </>
              )}
              {canChangeHiringManagers(data.status) && (
                <Link to="hiring-managers" className="secondary">
                  Change hiring managers
                </Link>
              )}
              {INTERVIEW_STATUS_CHANGES[data.status].map((target) => {
                const action = target as Target
                const blocked = action === 'SCHEDULED' && issues.length > 0
                return (
                  <button
                    key={action}
                    type="button"
                    className="secondary"
                    onClick={() => requestChange(action)}
                    disabled={status.busy || status.loading || blocked}
                    aria-describedby={blocked ? issuesId : undefined}
                  >
                    {INTERVIEW_STATUS_ACTIONS[action]}
                  </button>
                )
              })}
            </div>
          )}
          {issues.length > 0 && (
            <div id={issuesId}>
              <p>Before it can be scheduled, the interview needs (set them with Edit time and Change interviewers):</p>
              <ul>
                {issues.map((issue) => (
                  <li key={issue}>{issue}</li>
                ))}
              </ul>
            </div>
          )}
          <EvaluationResults interviewId={data.id} status={data.status} questions={data.questions} />
          <Competencies interview={data} />
          <Questions interview={data} />
          <ConfirmDialog
            open={pending !== null}
            title={pending ? CONFIRMATIONS[pending].title : ''}
            message={pending ? CONFIRMATIONS[pending].message : ''}
            confirmLabel={pending ? CONFIRMATIONS[pending].confirmLabel : 'Confirm'}
            cancelLabel="Go back"
            busy={status.busy}
            onConfirm={() => {
              if (pending) {
                void status.changeStatus(pending).finally(() => setPending(null))
              }
            }}
            onCancel={() => setPending(null)}
          />
        </>
      )}
    </>
  )
}

/** The interviewers or hiring managers by name, with those no longer available marked. */
function People({ people }: { people: readonly Interviewer[] }) {
  return people.length === 0 ? (
    <span className={styles.muted}>None yet</span>
  ) : (
    <ul className={interviewStyles.names}>
      {people.map((person) => (
        <li key={person.id}>
          {fullName(person)} <span className={styles.muted}>{person.email}</span>
          {!person.available && (
            <>
              {' '}
              <StatusBadge tone="warning">No longer available</StatusBadge>
            </>
          )}
        </li>
      ))}
    </ul>
  )
}

function Competencies({ interview }: { interview: Interview }) {
  return (
    <>
      <h2>Competencies</h2>
      <p className={styles.muted}>As copied from the template when the interview was created.</p>
      {interview.competencies.length === 0 ? (
        <p className={styles.muted}>No competencies.</p>
      ) : (
        <table>
          <caption className="visually-hidden">Competencies of the interview, in display order</caption>
          <thead>
            <tr>
              <th scope="col">Competency</th>
              <th scope="col">Category</th>
              <th scope="col">Weight</th>
              <th scope="col">Mandatory</th>
              <th scope="col">Minimum score</th>
            </tr>
          </thead>
          <tbody>
            {interview.competencies.map((item) => (
              <tr key={item.competencyId}>
                <th scope="row">{item.name}</th>
                <td>{CATEGORY_LABELS[item.category]}</td>
                <td>{item.weight}%</td>
                <td>{item.mandatory ? 'Yes' : 'No'}</td>
                <td>{item.minimumScore ?? '–'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  )
}

function Questions({ interview }: { interview: Interview }) {
  const competencies = new Map(interview.competencies.map((item) => [item.competencyId, item.name]))
  return (
    <>
      <h2>Questions</h2>
      <p className={styles.muted}>Only the interviewers see the questions' content, expected answers and rubrics.</p>
      {interview.questions.length === 0 ? (
        <p className={styles.muted}>No questions.</p>
      ) : (
        <table>
          <caption className="visually-hidden">Questions of the interview, in interview order</caption>
          <thead>
            <tr>
              <th scope="col">Question</th>
              <th scope="col">Competency</th>
              <th scope="col">Type</th>
              <th scope="col">Difficulty</th>
              <th scope="col">Minutes</th>
            </tr>
          </thead>
          <tbody>
            {interview.questions.map((question, index) => (
              <tr key={question.questionId}>
                {/* Numbered as in the workspace and the question notes */}
                <th scope="row">
                  {index + 1}. {question.title}
                </th>
                <td>{competencies.get(question.competencyId) ?? '–'}</td>
                <td>{TYPE_LABELS[question.type]}</td>
                <td>{DIFFICULTY_LABELS[question.difficulty]}</td>
                <td>
                  {question.allocatedDurationMinutes ?? '–'}{' '}
                  <span className={styles.muted}>(estimated {question.estimatedDurationMinutes})</span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  )
}
