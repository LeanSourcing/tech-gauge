import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { ApiError, errorMessage, isStaleVersion } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { ErrorState } from '../../../shared/components/ErrorState'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useOrderedList } from '../../../shared/hooks/useOrderedList'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import editorStyles from '../../../shared/styles/listEditor.module.css'
import styles from '../../../shared/styles/pages.module.css'
import { listActiveCompetencyOptions } from '../api'
import {
  MAX_COMPETENCIES,
  REQUIRED_TOTAL_WEIGHT,
  SCORES,
  type CompetencyReference,
  type InterviewTemplate,
  type TemplateCompetencyRequest,
} from '../types'

interface Row {
  competency: CompetencyReference
  weight: string
  mandatory: boolean
  /** Empty for none. */
  minimumScore: string
  /** The template's questions of this competency when the editor was opened; 0 for an added competency. */
  questionCount: number
}

type RowField = 'competencyId' | 'weight' | 'minimumScore'
/** Errors by competency ID, so that they stay with their row when the rows move. */
type RowErrors = Record<string, Partial<Record<RowField, string>>>

/** The backend reports row errors as `competencies[index].field`; it has none for `mandatory` alone. */
const ROW_ERROR = /^competencies\[(\d+)\]\.(competencyId|weight|minimumScore)$/

function toRow(item: InterviewTemplate['competencies'][number]): Row {
  return {
    competency: item.competency,
    weight: String(item.weight),
    mandatory: item.mandatory,
    minimumScore: item.minimumScore === null ? '' : String(item.minimumScore),
    questionCount: item.questionCount,
  }
}

function weightOf(row: Row): number {
  return /^\d+$/.test(row.weight.trim()) ? Number(row.weight.trim()) : 0
}

/** The backend's messages are lower-case clauses; shown as sentences. */
function asSentence(message: string): string {
  return `${message.charAt(0).toUpperCase()}${message.slice(1)}.`
}

interface TemplateCompetencyEditorProps {
  template: InterviewTemplate
  onSubmit: (competencies: TemplateCompetencyRequest[]) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else saved the template first. */
  onReload: () => void
}

/**
 * Edits a template's whole competency set, which is saved at once. The list order is the display order. Weights are
 * whole percentages totalling at most 100; an active template's must total 100, and it must stay complete, which the
 * backend checks.
 */
export function TemplateCompetencyEditor({ template, onSubmit, onCancel, onReload }: TemplateCompetencyEditorProps) {
  const options = useAsync((signal) => listActiveCompetencyOptions(signal), 'active-competencies')
  const id = useId()
  const form = useRef<HTMLFormElement>(null)
  const addSelect = useRef<HTMLSelectElement>(null)
  const saveButton = useRef<HTMLButtonElement>(null)
  const [initial] = useState(() => template.competencies.map(toRow))
  const ordered = useOrderedList<Row>(() => initial, {
    keyOf: (row) => row.competency.id,
    nameOf: (row) => row.competency.name,
    // The add select may only now be enabled again
    focusAfterRemove: () => (addSelect.current && !addSelect.current.disabled ? addSelect.current : saveButton.current)?.focus(),
  })
  const rows = ordered.items
  const [selected, setSelected] = useState('')
  const [rowErrors, setRowErrors] = useState<RowErrors>({})
  const [listErrors, setListErrors] = useState<string[]>([])
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [discarding, setDiscarding] = useState(false)
  /** Counts failed saves; each moves the focus to the first invalid field, so that its error is read. */
  const [errorsShown, setErrorsShown] = useState(0)

  const changed = JSON.stringify(rows) !== JSON.stringify(initial)
  useUnsavedChangesWarning(changed)
  const active = template.status === 'ACTIVE'
  const total = rows.reduce((sum, row) => sum + weightOf(row), 0)
  const available = (options.data?.items ?? []).filter((option) => !rows.some((row) => row.competency.id === option.id))

  useEffect(() => {
    if (errorsShown > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"], [data-row-error], [data-list-error]')?.focus()
    }
  }, [errorsShown])

  function add() {
    const option = available.find((candidate) => String(candidate.id) === selected)
    if (!option) {
      return
    }
    ordered.add({ competency: { ...option, active: true }, weight: '', mandatory: false, minimumScore: '', questionCount: 0 })
    setSelected('')
  }

  function validate(): { errors: RowErrors; list: string[] } {
    const errors: RowErrors = {}
    for (const row of rows) {
      const weight = row.weight.trim()
      if (!/^\d+$/.test(weight) || Number(weight) < 1 || Number(weight) > REQUIRED_TOTAL_WEIGHT) {
        errors[row.competency.id] = { weight: 'Enter a whole number from 1 to 100.' }
      }
    }
    const list: string[] = []
    if (total > REQUIRED_TOTAL_WEIGHT) {
      list.push(`The weights must not total more than ${REQUIRED_TOTAL_WEIGHT}; they total ${total}.`)
    } else if (active && total !== REQUIRED_TOTAL_WEIGHT) {
      list.push(`The template is active, so the weights must total ${REQUIRED_TOTAL_WEIGHT}; they total ${total}.`)
    }
    return { errors, list }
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
        errors[row.competency.id] = { ...errors[row.competency.id], [field]: violation.message }
      } else if (violation.field === 'competencies') {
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
    const { errors, list } = validate()
    setFormError(null)
    setStale(false)
    if (Object.keys(errors).length > 0 || list.length > 0) {
      showErrors(errors, list)
      return
    }
    setRowErrors({})
    setListErrors([])
    const submitted = rows
    setSubmitting(true)
    try {
      await onSubmit(
        submitted.map((row) => ({
          competencyId: row.competency.id,
          weight: Number(row.weight.trim()),
          mandatory: row.mandatory,
          minimumScore: row.mandatory && row.minimumScore ? Number(row.minimumScore) : null,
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

  const errorId = (competencyId: number, field: RowField) => `${id}-${competencyId}-${field}`
  const described = (competencyId: number, field: RowField) =>
    rowErrors[competencyId]?.[field] ? errorId(competencyId, field) : undefined
  const listErrorId = `${id}-list-error`

  return (
    <form ref={form} noValidate onSubmit={handleSubmit}>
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
          Some competencies have errors. They are shown in their rows.
        </p>
      )}
      {active && (
        <p className={styles.muted}>
          This template is active, so it must stay complete: the weights must total {REQUIRED_TOTAL_WEIGHT}, and every
          competency needs a question and every question a competency of the template.
        </p>
      )}
      <p className={styles.muted}>
        Removing a competency keeps its questions in the template, marked as outside its competencies. Remove them on
        the questions page.
      </p>
      <p>
        {/* Only the number is announced while typing; the explanation stays the same */}
        <span aria-live="polite" className={total === REQUIRED_TOTAL_WEIGHT ? styles.notice : undefined}>
          Total weight: {total} of {REQUIRED_TOTAL_WEIGHT}
        </span>
        {!active && (
          <>
            {' '}
            <span className={styles.muted}>(the template can be activated when the total is 100)</span>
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
        <p className={styles.muted}>No competencies yet. Add the first one below.</p>
      ) : (
        <table aria-describedby={listErrors.length > 0 ? listErrorId : undefined} className={editorStyles.table}>
          <caption className="visually-hidden">Competencies of {template.name}, in display order</caption>
          <thead>
            <tr>
              <th scope="col">Competency</th>
              <th scope="col">Weight (%)</th>
              <th scope="col">Mandatory</th>
              <th scope="col">Minimum score</th>
              <th scope="col">Questions</th>
              <th scope="col">Order</th>
              <th scope="col">
                <span className="visually-hidden">Remove</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row, index) => {
              const { competency } = row
              const errors = rowErrors[competency.id] ?? {}
              return (
                <tr key={competency.id}>
                  <th scope="row">
                    {competency.name}
                    {!competency.active && (
                      <>
                        {' '}
                        <span className={styles.muted}>(inactive)</span>
                      </>
                    )}
                    <div className={styles.muted}>{CATEGORY_LABELS[competency.category]}</div>
                    {errors.competencyId && (
                      <p id={errorId(competency.id, 'competencyId')} className={styles.error}>
                        {errors.competencyId}
                      </p>
                    )}
                  </th>
                  <td>
                    <input
                      type="number"
                      min={1}
                      max={REQUIRED_TOTAL_WEIGHT}
                      step={1}
                      inputMode="numeric"
                      className={editorStyles.narrow}
                      aria-label={`Weight of ${competency.name}`}
                      aria-invalid={errors.weight ? true : undefined}
                      aria-describedby={described(competency.id, 'weight')}
                      value={row.weight}
                      onChange={(event) => ordered.update(competency.id, { weight: event.target.value })}
                    />
                    {errors.weight && (
                      <p id={errorId(competency.id, 'weight')} className={styles.error}>
                        {errors.weight}
                      </p>
                    )}
                  </td>
                  <td>
                    <input
                      type="checkbox"
                      aria-label={`${competency.name} is mandatory`}
                      checked={row.mandatory}
                      onChange={(event) =>
                        ordered.update(competency.id, {
                          mandatory: event.target.checked,
                          minimumScore: event.target.checked ? row.minimumScore : '',
                        })
                      }
                    />
                  </td>
                  <td>
                    <select
                      aria-label={`Minimum score of ${competency.name}`}
                      aria-invalid={errors.minimumScore ? true : undefined}
                      aria-describedby={described(competency.id, 'minimumScore')}
                      value={row.minimumScore}
                      disabled={!row.mandatory}
                      onChange={(event) => ordered.update(competency.id, { minimumScore: event.target.value })}
                    >
                      <option value="">{row.mandatory ? 'None' : 'Only for mandatory'}</option>
                      {SCORES.map((score) => (
                        <option key={score} value={score}>
                          {score}
                        </option>
                      ))}
                    </select>
                    {errors.minimumScore && (
                      <p id={errorId(competency.id, 'minimumScore')} className={styles.error}>
                        {errors.minimumScore}
                      </p>
                    )}
                  </td>
                  <td>{row.questionCount > 0 ? row.questionCount : <span className={styles.muted}>None</span>}</td>
                  <td className={editorStyles.order}>
                    <button
                      type="button"
                      className="secondary"
                      ref={ordered.moveButtonRef(competency.id, 'up')}
                      aria-label={`Move ${competency.name} up`}
                      disabled={index === 0}
                      onClick={() => ordered.move(index, -1)}
                    >
                      ↑
                    </button>
                    <button
                      type="button"
                      className="secondary"
                      ref={ordered.moveButtonRef(competency.id, 'down')}
                      aria-label={`Move ${competency.name} down`}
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
                      aria-label={`Remove ${competency.name}`}
                      aria-describedby={described(competency.id, 'competencyId')}
                      // An error of the competency itself has no field of its own, so a failed save focuses here
                      data-row-error={errors.competencyId ? true : undefined}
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
      <div className={editorStyles.add}>
        {options.status === 'error' ? (
          <ErrorState error={options.error} onRetry={options.reload} />
        ) : (
          <>
            <div className={styles.filter}>
              <label htmlFor={`${id}-add`}>Add competency</label>
              <select
                id={`${id}-add`}
                ref={addSelect}
                value={selected}
                disabled={!options.data || rows.length >= MAX_COMPETENCIES}
                onChange={(event) => setSelected(event.target.value)}
              >
                <option value="">{options.data ? 'Choose an active competency' : 'Loading competencies…'}</option>
                {available.map((option) => (
                  <option key={option.id} value={option.id}>
                    {option.name} ({CATEGORY_LABELS[option.category]})
                  </option>
                ))}
              </select>
            </div>
            {options.data?.truncated && <p className={styles.muted}>Only the first 100 active competencies are listed.</p>}
            <button type="button" className="secondary" onClick={add} disabled={!selected}>
              Add
            </button>
            {rows.length >= MAX_COMPETENCIES && (
              <p className={styles.muted}>A template can have at most {MAX_COMPETENCIES} competencies.</p>
            )}
          </>
        )}
      </div>
      <div className={styles.actions}>
        <button ref={saveButton} type="submit" disabled={submitting}>
          {submitting ? 'Saving…' : 'Save competencies'}
        </button>
        <button type="button" className="secondary" onClick={() => (changed ? setDiscarding(true) : onCancel())} disabled={submitting}>
          Cancel
        </button>
      </div>
      <ConfirmDialog
        open={discarding}
        title="Discard your changes?"
        message="Your changes to the competencies have not been saved."
        confirmLabel="Discard changes"
        onConfirm={() => {
          setDiscarding(false)
          onCancel()
        }}
        onCancel={() => setDiscarding(false)}
      />
    </form>
  )
}
