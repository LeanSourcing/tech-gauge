import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { ApiError, errorMessage, isStaleVersion } from '../../../shared/api/problem'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { ErrorState } from '../../../shared/components/ErrorState'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { listActiveCompetencyOptions } from '../api'
import {
  MAX_COMPETENCIES,
  REQUIRED_TOTAL_WEIGHT,
  SCORES,
  type CompetencyReference,
  type EngineeringRole,
  type RoleCompetencyRequest,
} from '../types'
import editorStyles from './RoleCompetencyEditor.module.css'

interface Row {
  competency: CompetencyReference
  weight: string
  mandatory: boolean
  /** Empty for none. */
  minimumScore: string
  expectedScore: string
}

type RowField = 'competencyId' | 'weight' | 'minimumScore' | 'expectedScore'
/** Errors by competency ID, so that they stay with their row when the rows move. */
type RowErrors = Record<string, Partial<Record<RowField, string>>>

/** The backend reports row errors as `competencies[index].field`; it has none for `mandatory` alone. */
const ROW_ERROR = /^competencies\[(\d+)\]\.(competencyId|weight|minimumScore|expectedScore)$/

function toRow(item: EngineeringRole['competencies'][number]): Row {
  return {
    competency: item.competency,
    weight: String(item.weight),
    mandatory: item.mandatory,
    minimumScore: item.minimumScore === null ? '' : String(item.minimumScore),
    expectedScore: item.expectedScore === null ? '' : String(item.expectedScore),
  }
}

function weightOf(row: Row): number {
  return /^\d+$/.test(row.weight.trim()) ? Number(row.weight.trim()) : 0
}

interface RoleCompetencyEditorProps {
  role: EngineeringRole
  onSubmit: (competencies: RoleCompetencyRequest[]) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else saved the role first. */
  onReload: () => void
}

/**
 * Edits a role's whole competency set, which is saved at once. The list order is the display order. Weights are
 * whole percentages; an active role's weights must total 100, an inactive role's at most 100.
 */
export function RoleCompetencyEditor({ role, onSubmit, onCancel, onReload }: RoleCompetencyEditorProps) {
  const options = useAsync((signal) => listActiveCompetencyOptions(signal), 'active-competencies')
  const [rows, setRows] = useState<Row[]>(() => role.competencies.map(toRow))
  const [selected, setSelected] = useState('')
  const [rowErrors, setRowErrors] = useState<RowErrors>({})
  const [listError, setListError] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [announcement, setAnnouncement] = useState('')
  const id = useId()
  const form = useRef<HTMLFormElement>(null)
  const addSelect = useRef<HTMLSelectElement>(null)
  const saveButton = useRef<HTMLButtonElement>(null)
  const buttons = useRef(new Map<string, HTMLButtonElement>())
  /** A move button (`id:up` or `id:down`), the add select after a removal, or the first error after a failed save. */
  const pendingFocus = useRef<string | null>(null)
  const [errorsShown, setErrorsShown] = useState(0)

  const total = rows.reduce((sum, row) => sum + weightOf(row), 0)
  const available = (options.data?.items ?? []).filter((option) => !rows.some((row) => row.competency.id === option.id))

  // Focus is moved after rendering, when the target exists and is enabled:
  // after a move, the row's button, or the other one when the row reached an end;
  // after a removal, the add select, which may only now be enabled again;
  // after a failed save, the first invalid field, so that its error is read.
  useEffect(() => {
    const key = pendingFocus.current
    pendingFocus.current = null
    if (key === 'add') {
      ;(addSelect.current && !addSelect.current.disabled ? addSelect.current : saveButton.current)?.focus()
    } else if (key === 'error') {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    } else if (key) {
      const button = buttons.current.get(key)
      const [competencyId, direction] = key.split(':')
      const other = buttons.current.get(`${competencyId}:${direction === 'up' ? 'down' : 'up'}`)
      ;(button && !button.disabled ? button : other)?.focus()
    }
  }, [rows, errorsShown])

  function change(competencyId: number, changes: Partial<Row>) {
    setRows((current) => current.map((row) => (row.competency.id === competencyId ? { ...row, ...changes } : row)))
  }

  function add() {
    const option = available.find((candidate) => String(candidate.id) === selected)
    if (!option) {
      return
    }
    setRows((current) => [
      ...current,
      { competency: { ...option, active: true }, weight: '', mandatory: false, minimumScore: '', expectedScore: '' },
    ])
    setSelected('')
    setAnnouncement(`${option.name} added at the end of the list.`)
  }

  function remove(row: Row) {
    pendingFocus.current = 'add'
    setRows((current) => current.filter((candidate) => candidate !== row))
    setAnnouncement(`${row.competency.name} removed.`)
  }

  function move(index: number, offset: -1 | 1) {
    const row = rows[index]
    const next = [...rows]
    next.splice(index, 1)
    next.splice(index + offset, 0, row)
    pendingFocus.current = `${row.competency.id}:${offset < 0 ? 'up' : 'down'}`
    setRows(next)
    setAnnouncement(`${row.competency.name} moved to position ${index + offset + 1} of ${rows.length}.`)
  }

  function validate(): { errors: RowErrors; list: string | null } {
    const errors: RowErrors = {}
    for (const row of rows) {
      const found: Partial<Record<RowField, string>> = {}
      const weight = row.weight.trim()
      if (!/^\d+$/.test(weight) || Number(weight) < 1 || Number(weight) > REQUIRED_TOTAL_WEIGHT) {
        found.weight = 'Enter a whole number from 1 to 100.'
      }
      if (row.minimumScore && row.expectedScore && Number(row.expectedScore) < Number(row.minimumScore)) {
        found.expectedScore = 'Must not be lower than the minimum score.'
      }
      if (Object.keys(found).length > 0) {
        errors[row.competency.id] = found
      }
    }
    let list: string | null = null
    if (total > REQUIRED_TOTAL_WEIGHT) {
      list = `The weights must not total more than ${REQUIRED_TOTAL_WEIGHT}; they total ${total}.`
    } else if (role.active && total !== REQUIRED_TOTAL_WEIGHT) {
      list = `The role is active, so the weights must total ${REQUIRED_TOTAL_WEIGHT}; they total ${total}.`
    }
    return { errors, list }
  }

  /** Puts the backend's errors on the rows they belong to, by the index of the submitted list. */
  function showServerErrors(error: unknown, submitted: Row[]) {
    const errors: RowErrors = {}
    const other: string[] = []
    let list: string | null = null
    for (const violation of error instanceof ApiError ? (error.problem?.errors ?? []) : []) {
      const match = ROW_ERROR.exec(violation.field)
      const row = match ? submitted[Number(match[1])] : undefined
      if (match && row) {
        const field = match[2] as RowField
        errors[row.competency.id] = { ...errors[row.competency.id], [field]: violation.message }
      } else if (violation.field === 'competencies') {
        list ??= violation.message
      } else {
        other.push(`${violation.field}: ${violation.message}`)
      }
    }
    setRowErrors(errors)
    setListError(list)
    pendingFocus.current = 'error'
    setErrorsShown((count) => count + 1)
    const hasFieldErrors = Object.keys(errors).length > 0 || list !== null
    setFormError(other[0] ?? (hasFieldErrors ? null : errorMessage(error)))
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const { errors, list } = validate()
    setRowErrors(errors)
    setListError(list)
    setFormError(null)
    setStale(false)
    if (Object.keys(errors).length > 0 || list) {
      pendingFocus.current = 'error'
      setErrorsShown((count) => count + 1)
      return
    }
    const submitted = rows
    setSubmitting(true)
    try {
      await onSubmit(
        submitted.map((row) => ({
          competencyId: row.competency.id,
          weight: Number(row.weight.trim()),
          mandatory: row.mandatory,
          minimumScore: row.mandatory && row.minimumScore ? Number(row.minimumScore) : null,
          expectedScore: row.expectedScore ? Number(row.expectedScore) : null,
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
        {announcement}
      </p>
      {Object.keys(rowErrors).length > 0 && (
        <p role="alert" className={styles.error}>
          Some competencies have errors. They are shown in their rows.
        </p>
      )}
      <p>
        {/* Only the number is announced while typing; the explanation stays the same */}
        <span aria-live="polite" className={total === REQUIRED_TOTAL_WEIGHT ? styles.notice : undefined}>
          Total weight: {total} of {REQUIRED_TOTAL_WEIGHT}
        </span>{' '}
        <span className={styles.muted}>
          {role.active ? '(the role is active, so the total must be 100)' : '(the role can be activated when the total is 100)'}
        </span>
      </p>
      {listError && (
        <p id={listErrorId} role="alert" className={styles.error}>
          {listError}
        </p>
      )}
      {rows.length === 0 ? (
        <p className={styles.muted}>No competencies yet. Add the first one below.</p>
      ) : (
        <table aria-describedby={listError ? listErrorId : undefined} className={editorStyles.table}>
          <caption className="visually-hidden">Competencies of {role.name}, in display order</caption>
          <thead>
            <tr>
              <th scope="col">Competency</th>
              <th scope="col">Weight (%)</th>
              <th scope="col">Mandatory</th>
              <th scope="col">Minimum score</th>
              <th scope="col">Expected score</th>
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
                      className={editorStyles.weight}
                      aria-label={`Weight of ${competency.name}`}
                      aria-invalid={errors.weight ? true : undefined}
                      aria-describedby={described(competency.id, 'weight')}
                      value={row.weight}
                      onChange={(event) => change(competency.id, { weight: event.target.value })}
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
                        change(competency.id, {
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
                      onChange={(event) => change(competency.id, { minimumScore: event.target.value })}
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
                  <td>
                    <select
                      aria-label={`Expected score of ${competency.name}`}
                      aria-invalid={errors.expectedScore ? true : undefined}
                      aria-describedby={described(competency.id, 'expectedScore')}
                      value={row.expectedScore}
                      onChange={(event) => change(competency.id, { expectedScore: event.target.value })}
                    >
                      <option value="">None</option>
                      {SCORES.map((score) => (
                        <option key={score} value={score}>
                          {score}
                        </option>
                      ))}
                    </select>
                    {errors.expectedScore && (
                      <p id={errorId(competency.id, 'expectedScore')} className={styles.error}>
                        {errors.expectedScore}
                      </p>
                    )}
                  </td>
                  <td className={editorStyles.order}>
                    <button
                      type="button"
                      className="secondary"
                      ref={(element) => {
                        if (element) buttons.current.set(`${competency.id}:up`, element)
                        else buttons.current.delete(`${competency.id}:up`)
                      }}
                      aria-label={`Move ${competency.name} up`}
                      disabled={index === 0}
                      onClick={() => move(index, -1)}
                    >
                      ↑
                    </button>
                    <button
                      type="button"
                      className="secondary"
                      ref={(element) => {
                        if (element) buttons.current.set(`${competency.id}:down`, element)
                        else buttons.current.delete(`${competency.id}:down`)
                      }}
                      aria-label={`Move ${competency.name} down`}
                      disabled={index === rows.length - 1}
                      onClick={() => move(index, 1)}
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
                      onClick={() => remove(row)}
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
              <p className={styles.muted}>A role can have at most {MAX_COMPETENCIES} competencies.</p>
            )}
          </>
        )}
      </div>
      <div className={styles.actions}>
        <button ref={saveButton} type="submit" disabled={submitting}>
          {submitting ? 'Saving…' : 'Save competencies'}
        </button>
        <button type="button" className="secondary" onClick={onCancel} disabled={submitting}>
          Cancel
        </button>
      </div>
    </form>
  )
}
