import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { ApiError, errorMessage, isStaleVersion } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { STATUS_LABELS, STATUS_TONES } from '../../../shared/domain/lifecycleStatus'
import { DIFFICULTY_LABELS, TYPE_LABELS } from '../../../shared/domain/questionMetadata'
import { useOrderedList } from '../../../shared/hooks/useOrderedList'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import editorStyles from '../../../shared/styles/listEditor.module.css'
import styles from '../../../shared/styles/pages.module.css'
import {
  ALLOCATED_MINUTES_MAX,
  ALLOCATED_MINUTES_MIN,
  MAX_QUESTIONS,
  type CompetencyReference,
  type InterviewTemplate,
  type QuestionCandidate,
  type TemplateQuestionRequest,
} from '../types'
import { QuestionPicker } from './QuestionPicker'

interface Row {
  questionId: number
  title: string
  competency: CompetencyReference
  competencyInTemplate: boolean
  type: QuestionCandidate['type']
  difficulty: QuestionCandidate['difficulty']
  estimatedDurationMinutes: number
  status: InterviewTemplate['questions'][number]['status']
  versionNumber: number
  currentVersionNumber: number
  /** Set only when a newer version than the template's is available. */
  currentVersionId: number | null
  /** Take the newest version when saving. */
  useNewest: boolean
  /** Empty for none. */
  minutes: string
}

type RowField = 'questionId' | 'questionVersionId' | 'allocatedDurationMinutes'
/** Errors by question ID, so that they stay with their row when the rows move. */
type RowErrors = Record<string, Partial<Record<RowField, string>>>

/** The backend reports row errors as `questions[index].field`. */
const ROW_ERROR = /^questions\[(\d+)\]\.(questionId|questionVersionId|allocatedDurationMinutes)$/

function toRow(item: InterviewTemplate['questions'][number]): Row {
  return {
    questionId: item.questionId,
    title: item.title,
    competency: item.competency,
    competencyInTemplate: item.competencyInTemplate,
    type: item.type,
    difficulty: item.difficulty,
    estimatedDurationMinutes: item.estimatedDurationMinutes,
    status: item.status,
    versionNumber: item.versionNumber,
    currentVersionNumber: item.currentVersionNumber,
    currentVersionId: item.newerVersionAvailable ? item.currentQuestionVersionId : null,
    useNewest: false,
    minutes: item.allocatedDurationMinutes === null ? '' : String(item.allocatedDurationMinutes),
  }
}

/**
 * A question from the picker that was not in the saved template: active, of one of the template's competencies, with
 * its current version. A question removed and added again gets its saved row back, because the backend keeps the
 * version it already had (and so shows "Use version N" again).
 */
function newRow(question: QuestionCandidate): Row {
  return {
    questionId: question.id,
    title: question.title,
    competency: question.competency,
    competencyInTemplate: true,
    type: question.type,
    difficulty: question.difficulty,
    estimatedDurationMinutes: question.estimatedDurationMinutes,
    status: 'ACTIVE',
    versionNumber: question.currentVersionNumber,
    currentVersionNumber: question.currentVersionNumber,
    currentVersionId: null,
    useNewest: false,
    minutes: '',
  }
}

function minutesOf(row: Row): number {
  return /^\d+$/.test(row.minutes.trim()) ? Number(row.minutes.trim()) : 0
}

/** The backend's messages are lower-case clauses; shown as sentences. */
function asSentence(message: string): string {
  return `${message.charAt(0).toUpperCase()}${message.slice(1)}.`
}

interface TemplateQuestionEditorProps {
  template: InterviewTemplate
  onSubmit: (questions: TemplateQuestionRequest[]) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else saved the template first. */
  onReload: () => void
}

/**
 * Edits a template's whole question list, which is saved at once. The list order is the interview order. Each
 * question keeps the version it was added with unless the newest version is chosen. The minutes allotted are compared
 * with the interview's duration but may exceed it. An active template must stay complete, which the backend checks.
 */
export function TemplateQuestionEditor({ template, onSubmit, onCancel, onReload }: TemplateQuestionEditorProps) {
  const id = useId()
  const formId = `${id}-form`
  const form = useRef<HTMLFormElement>(null)
  const pickerHeading = useRef<HTMLHeadingElement>(null)
  const [initial] = useState(() => template.questions.map(toRow))
  const ordered = useOrderedList<Row>(() => initial, {
    keyOf: (row) => row.questionId,
    nameOf: (row) => row.title,
    focusAfterRemove: () => pickerHeading.current?.focus(),
  })
  const rows = ordered.items
  const [rowErrors, setRowErrors] = useState<RowErrors>({})
  const [listErrors, setListErrors] = useState<string[]>([])
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [discarding, setDiscarding] = useState(false)
  /**
   * Counts failed saves; each moves the focus to the first invalid field (or, for an error of a question itself, its
   * Remove button), so that its error is read.
   */
  const [errorsShown, setErrorsShown] = useState(0)

  const changed = JSON.stringify(rows) !== JSON.stringify(initial)
  useUnsavedChangesWarning(changed)
  const total = rows.reduce((sum, row) => sum + minutesOf(row), 0)
  const addedIds = new Set(rows.map((row) => row.questionId))

  useEffect(() => {
    if (errorsShown > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"], [data-row-error], [data-list-error]')?.focus()
    }
  }, [errorsShown])

  function validate(): RowErrors {
    const errors: RowErrors = {}
    for (const row of rows) {
      const minutes = row.minutes.trim()
      if (
        minutes !== '' &&
        (!/^\d+$/.test(minutes) || Number(minutes) < ALLOCATED_MINUTES_MIN || Number(minutes) > ALLOCATED_MINUTES_MAX)
      ) {
        errors[row.questionId] = {
          allocatedDurationMinutes: `Enter a whole number from ${ALLOCATED_MINUTES_MIN} to ${ALLOCATED_MINUTES_MAX}, or leave it empty.`,
        }
      }
    }
    return errors
  }

  function showErrors(errors: RowErrors, list: string[]) {
    setRowErrors(errors)
    setListErrors(list)
    setErrorsShown((count) => count + 1)
  }

  /** Puts the backend's errors on the rows they belong to, by the index of the submitted list. */
  function showServerErrors(error: unknown, submitted: Row[]) {
    const errors: RowErrors = {}
    const list: string[] = []
    const other: string[] = []
    for (const violation of error instanceof ApiError ? (error.problem?.errors ?? []) : []) {
      const match = ROW_ERROR.exec(violation.field)
      const row = match ? submitted[Number(match[1])] : undefined
      if (match && row) {
        const field = match[2] as RowField
        errors[row.questionId] = { ...errors[row.questionId], [field]: violation.message }
      } else if (violation.field === 'questions') {
        list.push(asSentence(violation.message))
      } else {
        other.push(`${violation.field}: ${violation.message}`)
      }
    }
    showErrors(errors, list)
    const hasFieldErrors = Object.keys(errors).length > 0 || list.length > 0
    setFormError(other[0] ?? (hasFieldErrors ? null : errorMessage(error)))
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const errors = validate()
    setFormError(null)
    setStale(false)
    if (Object.keys(errors).length > 0) {
      showErrors(errors, [])
      return
    }
    setRowErrors({})
    setListErrors([])
    const submitted = rows
    setSubmitting(true)
    try {
      await onSubmit(
        submitted.map((row) => ({
          questionId: row.questionId,
          questionVersionId: row.useNewest ? row.currentVersionId : null,
          allocatedDurationMinutes: row.minutes.trim() ? Number(row.minutes.trim()) : null,
        })),
      )
    } catch (error) {
      if (isStaleVersion(error)) {
        setStale(true)
      } else {
        showServerErrors(error, submitted)
      }
    } finally {
      setSubmitting(false)
    }
  }

  const errorId = (questionId: number, field: RowField) => `${id}-${questionId}-${field}`
  const listErrorId = `${id}-list-error`
  /** Errors of the question itself and of its version, shown under its title. */
  const questionErrors = (questionId: number) =>
    (['questionId', 'questionVersionId'] as const).filter((field) => rowErrors[questionId]?.[field])

  return (
    <>
      <form id={formId} ref={form} noValidate onSubmit={handleSubmit}>
        {stale && <ConflictMessage onReload={onReload} />}
        {formError && (
          <p role="alert" className={styles.error}>
            {formError}
          </p>
        )}
        <p role="status" className="visually-hidden">
          {ordered.announcement}
        </p>
        {Object.keys(rowErrors).length > 0 && (
          <p role="alert" className={styles.error}>
            Some questions have errors. They are shown in their rows.
          </p>
        )}
        {template.status === 'ACTIVE' && (
          <p className={styles.muted}>
            This template is active, so it must stay complete: every competency needs a question and every question a
            competency of the template.
          </p>
        )}
        <p>
          <span aria-live="polite">
            Time allotted: {total} of {template.durationMinutes} minutes
          </span>
          {total > template.durationMinutes && (
            <>
              {' '}
              <StatusBadge tone="warning">Longer than the interview</StatusBadge>
            </>
          )}
        </p>
        {listErrors.length > 0 && (
          <div id={listErrorId} role="alert" tabIndex={-1} data-list-error className={styles.error}>
            {listErrors.map((message, index) => (
              <p key={index}>{message}</p>
            ))}
          </div>
        )}
        {rows.length === 0 ? (
          <p className={styles.muted}>No questions yet. Add them below.</p>
        ) : (
          <table aria-describedby={listErrors.length > 0 ? listErrorId : undefined} className={editorStyles.table}>
            <caption className="visually-hidden">Questions of {template.name}, in interview order</caption>
            <thead>
              <tr>
                <th scope="col">Question</th>
                <th scope="col">Competency</th>
                <th scope="col">Type and difficulty</th>
                <th scope="col">Minutes</th>
                <th scope="col">Version</th>
                <th scope="col">Order</th>
                <th scope="col">
                  <span className="visually-hidden">Remove</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row, index) => {
                const errors = rowErrors[row.questionId] ?? {}
                const ownErrors = questionErrors(row.questionId)
                const minutesError = errors.allocatedDurationMinutes
                return (
                  <tr key={row.questionId}>
                    <th scope="row">
                      {row.title}
                      {row.status !== 'ACTIVE' && (
                        <>
                          {' '}
                          <StatusBadge tone={STATUS_TONES[row.status]}>{`${STATUS_LABELS[row.status]} question`}</StatusBadge>
                        </>
                      )}
                      {ownErrors.map((field) => (
                        <p key={field} id={errorId(row.questionId, field)} className={styles.error}>
                          {errors[field]}
                        </p>
                      ))}
                    </th>
                    <td>
                      {row.competency.name}
                      {!row.competencyInTemplate && (
                        <>
                          {' '}
                          <StatusBadge tone="warning">Not in the template</StatusBadge>
                        </>
                      )}
                    </td>
                    <td>
                      {TYPE_LABELS[row.type]}
                      <div className={styles.muted}>{DIFFICULTY_LABELS[row.difficulty]}</div>
                    </td>
                    <td>
                      <input
                        type="number"
                        min={ALLOCATED_MINUTES_MIN}
                        max={ALLOCATED_MINUTES_MAX}
                        step={1}
                        inputMode="numeric"
                        className={editorStyles.narrow}
                        aria-label={`Minutes for ${row.title}`}
                        aria-invalid={minutesError ? true : undefined}
                        aria-describedby={
                          minutesError ? errorId(row.questionId, 'allocatedDurationMinutes') : `${id}-${row.questionId}-estimate`
                        }
                        value={row.minutes}
                        onChange={(event) => ordered.update(row.questionId, { minutes: event.target.value })}
                      />
                      <div id={`${id}-${row.questionId}-estimate`} className={styles.muted}>
                        Estimated {row.estimatedDurationMinutes}
                      </div>
                      {minutesError && (
                        <p id={errorId(row.questionId, 'allocatedDurationMinutes')} className={styles.error}>
                          {minutesError}
                        </p>
                      )}
                    </td>
                    <td>
                      Version {row.versionNumber}
                      {row.currentVersionId !== null && (
                        <div>
                          <label>
                            <input
                              type="checkbox"
                              aria-label={`Use version ${row.currentVersionNumber} of ${row.title}`}
                              checked={row.useNewest}
                              onChange={(event) => ordered.update(row.questionId, { useNewest: event.target.checked })}
                            />{' '}
                            Use version {row.currentVersionNumber}
                          </label>
                        </div>
                      )}
                    </td>
                    <td className={editorStyles.order}>
                      <button
                        type="button"
                        className="secondary"
                        ref={ordered.moveButtonRef(row.questionId, 'up')}
                        aria-label={`Move ${row.title} up`}
                        disabled={index === 0}
                        onClick={() => ordered.move(index, -1)}
                      >
                        ↑
                      </button>
                      <button
                        type="button"
                        className="secondary"
                        ref={ordered.moveButtonRef(row.questionId, 'down')}
                        aria-label={`Move ${row.title} down`}
                        disabled={index === rows.length - 1}
                        onClick={() => ordered.move(index, 1)}
                      >
                        ↓
                      </button>
                    </td>
                    <td>
                      <button
                        type="button"
                        className="secondary"
                        aria-label={`Remove ${row.title}`}
                        aria-describedby={ownErrors.length > 0 ? errorId(row.questionId, ownErrors[0]) : undefined}
                        // Errors of the question itself have no field of their own, so a failed save focuses here
                        data-row-error={ownErrors.length > 0 ? true : undefined}
                        onClick={() => ordered.remove(row)}
                      >
                        Remove
                      </button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        )}
        {rows.length >= MAX_QUESTIONS && <p className={styles.muted}>A template can have at most {MAX_QUESTIONS} questions.</p>}
      </form>
      <QuestionPicker
        template={template}
        addedIds={addedIds}
        full={rows.length >= MAX_QUESTIONS}
        onAdd={(question) => ordered.add(initial.find((row) => row.questionId === question.id) ?? newRow(question))}
        headingRef={pickerHeading}
      />
      <div className={styles.actions}>
        <button type="submit" form={formId} disabled={submitting}>
          {submitting ? 'Saving…' : 'Save questions'}
        </button>
        <button type="button" className="secondary" onClick={() => (changed ? setDiscarding(true) : onCancel())} disabled={submitting}>
          Cancel
        </button>
      </div>
      <ConfirmDialog
        open={discarding}
        title="Discard your changes?"
        message="Your changes to the questions have not been saved."
        confirmLabel="Discard changes"
        onConfirm={() => {
          setDiscarding(false)
          onCancel()
        }}
        onCancel={() => setDiscarding(false)}
      />
    </>
  )
}
