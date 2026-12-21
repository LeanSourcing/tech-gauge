import { useId } from 'react'
import { Link } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusFeedback } from '../../../shared/components/StatusFeedback'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { STATUS_ACTIONS, STATUS_LABELS, STATUS_TONES } from '../../../shared/domain/lifecycleStatus'
import { DIFFICULTY_LABELS, TYPE_LABELS } from '../../../shared/domain/questionMetadata'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useStatusChange } from '../../../shared/hooks/useStatusChange'
import styles from '../../../shared/styles/pages.module.css'
import { changeInterviewTemplateStatus, getInterviewTemplate } from '../api'
import { REQUIRED_TOTAL_WEIGHT, type InterviewTemplate, type TemplateStatus } from '../types'

const INACTIVE = (
  <>
    {' '}
    <span className={styles.muted}>(inactive)</span>
  </>
)

/** The backend's issues are lower-case clauses ("the competency X has no questions"); shown as sentences. */
function asSentence(issue: string): string {
  return `${issue.charAt(0).toUpperCase()}${issue.slice(1)}.`
}

function statusNotice(target: TemplateStatus): string {
  return target === 'ARCHIVED'
    ? 'The interview template has been archived.'
    : 'The interview template is now active and can be used for interviews.'
}

/**
 * Technical administrators only: the template with its competencies and questions (metadata only, never the
 * questions' content). Draft and active templates can be edited; archived ones are read-only until reactivated.
 * Activation is offered once nothing prevents it; the backend checks again.
 */
export function InterviewTemplateDetailsPage() {
  const id = useIdParam()
  const reasonsId = useId()
  const loaded = useAsync((signal) => getInterviewTemplate(id, signal), id)
  const status = useStatusChange(
    id,
    loaded,
    (target: TemplateStatus, version) => changeInterviewTemplateStatus(id, { status: target, version }),
    statusNotice,
  )
  const { data } = status
  const issues = data?.activationIssues ?? []

  return (
    <>
      <p>
        <Link to="/interview-templates">All interview templates</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.name : 'Interview template'}</h1>
      <StatusFeedback notice={status.notice} error={status.error} onReload={status.reload} />
      {status.loadError !== null && <ErrorState error={status.loadError} onRetry={status.reload} />}
      {!data ? (
        status.loadError === null && <LoadingState label="Loading the interview template" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={status.loading}>
            <dt>Status</dt>
            <dd>
              <StatusBadge tone={STATUS_TONES[data.status]}>{STATUS_LABELS[data.status]}</StatusBadge>
            </dd>
            <dt>Engineering role</dt>
            <dd>
              <Link to={`/engineering-roles/${data.engineeringRole.id}`}>{data.engineeringRole.name}</Link>
              {!data.engineeringRole.active && INACTIVE}
            </dd>
            <dt>Seniority level</dt>
            <dd>
              {data.seniorityLevel.name}
              {!data.seniorityLevel.active && INACTIVE}
            </dd>
            <dt>Interview duration</dt>
            <dd>{data.durationMinutes} minutes</dd>
            <dt>Time allotted to questions</dt>
            <dd>
              {data.totalAllocatedMinutes} of {data.durationMinutes} minutes
            </dd>
            <dt>Description</dt>
            <dd className={styles.multiline}>{data.description ?? <span className={styles.muted}>No description</span>}</dd>
            <dt>Created</dt>
            <dd>
              <DateTime value={data.createdAt} />
            </dd>
            <dt>Last changed</dt>
            <dd>
              <DateTime value={data.updatedAt} />
            </dd>
          </dl>
          <div className={styles.actions}>
            {data.status !== 'ARCHIVED' && (
              <Link to="edit" className="secondary">
                Edit details
              </Link>
            )}
            {STATUS_ACTIONS[data.status].map((action) => {
              // A draft lists what prevents activation; an archived template's issues are checked when it is reactivated
              const blocked = action.target === 'ACTIVE' && data.status === 'DRAFT' && issues.length > 0
              return (
                <button
                  key={action.target}
                  type="button"
                  className="secondary"
                  onClick={() => (action.target === 'ARCHIVED' ? status.setConfirming(true) : status.changeStatus(action.target))}
                  disabled={status.busy || status.loading || blocked}
                  aria-describedby={blocked ? reasonsId : undefined}
                >
                  {action.label}
                </button>
              )
            })}
          </div>
          {issues.length > 0 && (
            <div id={reasonsId}>
              <p>
                {data.status === 'DRAFT'
                  ? 'The template can be activated when these are resolved:'
                  : 'The template no longer meets every rule for activation:'}
              </p>
              <ul>
                {/* Two questions may share a title, so the same text can appear twice */}
                {issues.map((issue, index) => (
                  <li key={index}>{asSentence(issue)}</li>
                ))}
              </ul>
            </div>
          )}
          {data.status === 'ARCHIVED' && (
            <p className={styles.muted}>Archived templates cannot be changed. Reactivate the template to change it.</p>
          )}
          <Competencies template={data} />
          <Questions template={data} />
          <ConfirmDialog
            open={status.confirming}
            title="Archive this interview template?"
            message={`${data.name} can no longer be used for new interviews or changed. Interviews that already use it keep their copy. You can reactivate it later.`}
            confirmLabel="Archive"
            busy={status.busy}
            onConfirm={() => status.changeStatus('ARCHIVED')}
            onCancel={() => status.setConfirming(false)}
          />
        </>
      )}
    </>
  )
}

function Competencies({ template }: { template: InterviewTemplate }) {
  return (
    <>
      <h2>Competencies</h2>
      <p>
        Total weight: {template.totalWeight} of {REQUIRED_TOTAL_WEIGHT}
      </p>
      {template.status !== 'ARCHIVED' && (
        <p>
          <Link to="competencies" className="secondary">
            Edit competencies
          </Link>
        </p>
      )}
      {template.competencies.length === 0 ? (
        <p className={styles.muted}>No competencies yet.</p>
      ) : (
        <table>
          <caption className="visually-hidden">Competencies of {template.name}, in display order</caption>
          <thead>
            <tr>
              <th scope="col">Competency</th>
              <th scope="col">Category</th>
              <th scope="col">Weight</th>
              <th scope="col">Mandatory</th>
              <th scope="col">Minimum score</th>
              <th scope="col">Questions</th>
            </tr>
          </thead>
          <tbody>
            {template.competencies.map((item) => (
              <tr key={item.competency.id}>
                <th scope="row">
                  <Link to={`/competencies/${item.competency.id}`}>{item.competency.name}</Link>
                  {!item.competency.active && INACTIVE}
                </th>
                <td>{CATEGORY_LABELS[item.competency.category]}</td>
                <td>{item.weight}%</td>
                <td>{item.mandatory ? 'Yes' : 'No'}</td>
                <td>{item.minimumScore ?? '–'}</td>
                <td>{item.questionCount > 0 ? item.questionCount : <StatusBadge tone="warning">No questions</StatusBadge>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  )
}

function Questions({ template }: { template: InterviewTemplate }) {
  return (
    <>
      <h2>Questions</h2>
      {template.status !== 'ARCHIVED' && (
        <p>
          <Link to="questions" className="secondary">
            Edit questions
          </Link>{' '}
          <span className={styles.muted}>Each question keeps the version it was added with until you choose a newer one.</span>
        </p>
      )}
      {template.questions.length === 0 ? (
        <p className={styles.muted}>No questions yet.</p>
      ) : (
        <table>
          <caption className="visually-hidden">Questions of {template.name}, in interview order</caption>
          <thead>
            <tr>
              <th scope="col">Question</th>
              <th scope="col">Competency</th>
              <th scope="col">Type</th>
              <th scope="col">Difficulty</th>
              <th scope="col">Minutes</th>
              <th scope="col">Version</th>
              <th scope="col">Notes</th>
            </tr>
          </thead>
          <tbody>
            {template.questions.map((question) => (
              <tr key={question.questionId}>
                <th scope="row">
                  <Link to={`/questions/${question.questionId}`}>{question.title}</Link>
                </th>
                <td>{question.competency.name}</td>
                <td>{TYPE_LABELS[question.type]}</td>
                <td>{DIFFICULTY_LABELS[question.difficulty]}</td>
                <td>
                  {question.allocatedDurationMinutes ?? '–'}{' '}
                  <span className={styles.muted}>(estimated {question.estimatedDurationMinutes})</span>
                </td>
                <td>
                  Version {question.versionNumber}
                  {question.newerVersionAvailable && (
                    <>
                      {' '}
                      <StatusBadge tone="warning">{`Version ${question.currentVersionNumber} available`}</StatusBadge>
                    </>
                  )}
                </td>
                <td>
                  {question.status === 'ACTIVE' && question.competencyInTemplate && '–'}
                  {question.status !== 'ACTIVE' && (
                    <StatusBadge tone={STATUS_TONES[question.status]}>{`${STATUS_LABELS[question.status]} question`}</StatusBadge>
                  )}{' '}
                  {!question.competencyInTemplate && <StatusBadge tone="warning">Competency not in the template</StatusBadge>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  )
}
