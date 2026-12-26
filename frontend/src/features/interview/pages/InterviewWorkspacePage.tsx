import { Fragment, useEffect, useEffectEvent, useRef } from 'react'
import { Link, useSearchParams } from 'react-router'
import { ApiError } from '../../../shared/api/problem'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import styles from '../../../shared/styles/pages.module.css'
import { CompetencyScore } from '../../evaluation/components/CompetencyScore'
import { EvaluationProvider } from '../../evaluation/components/EvaluationProvider'
import { EvaluationStatus } from '../../evaluation/components/EvaluationStatus'
import { EvaluationSummary } from '../../evaluation/components/EvaluationSummary'
import { QuestionMark } from '../../evaluation/components/QuestionMark'
import { SaveBar } from '../../evaluation/components/SaveBar'
import { useEvaluation, type EvaluationState, type StepHref } from '../../evaluation/components/useEvaluation'
import { competencyScoreLabel, missingForSubmission, type EvaluatedCompetency, type EvaluatedQuestion } from '../../evaluation/types'
import { getWorkspace } from '../api'
import { WorkspaceQuestionView } from '../components/WorkspaceQuestionView'
import { WorkspaceStepper, type WorkspaceStep } from '../components/WorkspaceStepper'
import stepperStyles from '../../../shared/styles/stepper.module.css'
import interviewStyles from '../interview.module.css'
import {
  fullName,
  INTERVIEW_STATUS_LABELS,
  INTERVIEW_STATUS_TONES,
  questionsByCompetency,
  stepSearch,
  type InterviewCompetency,
  type InterviewWorkspace,
  type WorkspaceQuestion,
} from '../types'

function competencySummary(competency: InterviewCompetency): string {
  const mandatory = competency.mandatory
    ? `mandatory${competency.minimumScore !== null ? `, minimum score ${competency.minimumScore}` : ''}`
    : 'not mandatory'
  return `${CATEGORY_LABELS[competency.category]} · weight ${competency.weight}% · ${mandatory}`
}

const stepHref: StepHref = stepSearch

/**
 * Assigned interviewers only: the interview as steps (W1-W10). The overview with the details and the evaluation's
 * status; one step per competency with its questions in full (I46, I47) and the interviewer's score at the end; other
 * questions, if any; the summary with the recommendation, the texts and the submission. The step is in the address.
 * Starting and completing the interview stay with HR. Any interview the caller may not see is answered with 404.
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
      {!workspace ? (
        loaded.status !== 'error' && <LoadingState label="Loading the interview" />
      ) : (
        <EvaluationProvider
          // Each interview starts afresh, its draft included
          key={workspace.id}
          interviewId={workspace.id}
          status={workspace.status}
          competencies={workspace.competencies.map((competency) => ({
            competencyId: competency.competencyId,
            name: competency.name,
            summary: competencySummary(competency),
            calculated: workspace.questions.some((question) => question.competencyId === competency.competencyId),
          }))}
          questions={workspace.questions.map((question, index) => ({
            questionId: question.questionId,
            number: index + 1,
            title: question.title,
            competencyId: question.competencyId,
          }))}
          stepHref={stepHref}
        >
          <Workspace workspace={workspace} />
        </EvaluationProvider>
      )}
    </>
  )
}

/**
 * A competency's status in the stepper, or null before the evaluation (K5): for a competency with questions how many
 * are marked and, once there is one, the score calculated at the last save, left out while the question scores have
 * changed since (review of Step 42); for one without, its score as entered.
 */
function competencyStatus(state: EvaluationState, competencyId: number, questionIds: readonly number[]): string | null {
  const content =
    state.kind === 'draft'
      ? { scores: state.form.draft.scores, marks: state.form.draft.questions }
      : state.kind === 'submitted'
        ? { scores: state.evaluation.scores, marks: state.evaluation.questions }
        : null
  if (!content) {
    return null
  }
  const score = content.scores.find((item) => item.competencyId === competencyId)?.score ?? null
  if (questionIds.length === 0) {
    return score === null ? 'no score yet' : `score ${score}`
  }
  const marked = content.marks.filter((mark) => questionIds.includes(mark.questionId) && (mark.score !== null || mark.notAsked)).length
  // While the question scores differ from the save, the score shown would be the old mean: none until it is saved
  const scoreOf = (marks: readonly { questionId: number; score: number | null }[], questionId: number) =>
    marks.find((mark) => mark.questionId === questionId)?.score ?? null
  const outdated =
    state.kind === 'draft' && questionIds.some((id) => scoreOf(state.form.saved.questions, id) !== scoreOf(state.form.draft.questions, id))
  return `${marked} of ${questionIds.length} marked${score === null || outdated ? '' : `, score ${competencyScoreLabel(score, true)}`}`
}

function summaryStatus(state: EvaluationState, competencies: readonly EvaluatedCompetency[], questions: readonly EvaluatedQuestion[]): string | null {
  if (state.kind === 'submitted') {
    return 'submitted'
  }
  if (state.kind !== 'draft') {
    return null
  }
  const missing = missingForSubmission(state.form.draft, competencies, questions).length
  return missing === 0 ? 'ready to submit' : `${missing} ${missing === 1 ? 'item' : 'items'} missing`
}

function Workspace({ workspace }: { workspace: InterviewWorkspace }) {
  const { state, competencies, questions } = useEvaluation()
  const [params, setParams] = useSearchParams()
  const heading = useRef<HTMLHeadingElement>(null)
  const { groups, others } = questionsByCompetency(workspace)
  const numbers = new Map(workspace.questions.map((question, index) => [question.questionId, index + 1]))
  const steps: WorkspaceStep[] = [
    { id: 'overview', title: 'Overview', status: null },
    ...workspace.competencies.map((competency) => ({
      id: String(competency.competencyId),
      title: competency.name,
      status: competencyStatus(
        state,
        competency.competencyId,
        questions.filter((question) => question.competencyId === competency.competencyId).map((question) => question.questionId),
      ),
    })),
    ...(others.length > 0 ? [{ id: 'others', title: 'Other questions', status: null }] : []),
    { id: 'summary', title: 'Summary', status: summaryStatus(state, competencies, questions) },
  ]
  const requested = params.get('step')
  const found = steps.findIndex((step) => step.id === requested)
  const index = Math.max(0, found)
  const current = steps[index]
  // A step the interview does not have opens the overview, and the address says so (review of Step 38)
  const unknown = requested !== null && found === -1
  useEffect(() => {
    if (unknown) {
      setParams({}, { replace: true })
    }
  }, [unknown, setParams])

  // Moving to another step saves the draft in the background (W2) and moves the focus to the step's heading (W7)
  const onStepChange = useEffectEvent(() => {
    if (state.kind === 'draft') {
      void state.form.saveInBackground()
    }
    heading.current?.focus()
  })
  const previous = useRef(current.id)
  useEffect(() => {
    if (previous.current !== current.id) {
      previous.current = current.id
      onStepChange()
    }
  }, [current.id])
  // After starting or submitting, which mount the steps again, the step the interviewer is on takes the focus
  const justActed = (state.kind === 'draft' && state.started) || (state.kind === 'submitted' && state.notice !== null)
  useEffect(() => {
    if (justActed) {
      heading.current?.focus()
    }
  }, [justActed])

  const before = index > 0 ? steps[index - 1] : null
  const after = index < steps.length - 1 ? steps[index + 1] : null
  const group = groups.find(({ competency }) => String(competency.competencyId) === current.id)

  return (
    <>
      <WorkspaceStepper steps={steps} current={current.id} />
      <section aria-labelledby="step-heading" className={`${stepperStyles.stepPanel} ${interviewStyles.step}`}>
        <h2 id="step-heading" ref={heading} tabIndex={-1}>
          {current.id === 'summary' ? 'Summary' : current.title}
        </h2>
        {current.id === 'overview' && <Overview workspace={workspace} />}
        {group && (
          <>
            <p className={styles.muted}>{competencySummary(group.competency)}</p>
            <Questions questions={group.questions} numbers={numbers} empty="No questions for this competency." />
            <CompetencyScore competencyId={group.competency.competencyId} name={group.competency.name} />
          </>
        )}
        {current.id === 'others' && <Questions questions={others} numbers={numbers} empty="" />}
        {current.id === 'summary' && <EvaluationSummary />}
        <nav aria-label="Previous and next step" className={interviewStyles.stepLinks}>
          {before && <Link to={stepSearch(before.id)}>Previous: {before.title}</Link>}
          {after && <Link to={stepSearch(after.id)}>Next: {after.title}</Link>}
        </nav>
      </section>
      <SaveBar />
    </>
  )
}

function Questions({ questions, numbers, empty }: { questions: WorkspaceQuestion[]; numbers: Map<number, number>; empty: string }) {
  if (questions.length === 0) {
    return <p className={styles.muted}>{empty}</p>
  }
  // The mark next to the question rather than inside it: the question's content does not render again while typing (R1)
  return questions.map((question) => {
    const number = numbers.get(question.questionId) ?? 0
    return (
      <Fragment key={question.questionId}>
        <WorkspaceQuestionView question={question} number={number} />
        <QuestionMark question={{ questionId: question.questionId, number, title: question.title, competencyId: question.competencyId }} />
      </Fragment>
    )
  })
}

function Overview({ workspace }: { workspace: InterviewWorkspace }) {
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
        <dt>Questions</dt>
        <dd>
          {workspace.questions.length} in {workspace.competencies.length} competencies
        </dd>
      </dl>
      <p className={interviewStyles.confidential}>
        Expected answers and rubrics are confidential: they are for the interviewers of this interview only. Do not share
        them with the candidate.
      </p>
      <EvaluationStatus />
    </>
  )
}
